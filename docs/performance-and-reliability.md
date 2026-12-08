# PolyglotMesh performance and reliability

## Execution architecture

The execution request path is:

1. React sends `POST /api/executions` with a language and source code.
2. `ExecutionController` dispatches the call to the bounded Elastic scheduler.
3. `ExecutionService` validates the language, source length, and runtime/provider state.
4. `ContainerExecutionProvider` starts one worker container, writes the JSON request to stdin, waits up to 20 seconds, reads a bounded stdout response, and validates the result.
5. `ExecutionHistoryService` persists the response and source with MongoDB.
6. The API returns the execution response or a sanitized HTTP error.

The Docker worker is `polyglotmesh-js-worker:day5` in the current local verification. Guest execution time is reported by `WorkerMain`; it excludes container startup and backend/MongoDB latency.

## Measurement methodology

The repeatable Docker benchmark is `ContainerExecutionBenchmarkTest`. It executes 10 controlled JavaScript expressions through `ContainerExecutionProvider`, records wall-clock provider duration in milliseconds, and requires 10 successes and 0 failures. It does not measure guest execution separately.

Live HTTP verification used Windows `HttpClient` against `POST /api/executions` on `127.0.0.1:8080`. Each elapsed interval covers HTTP dispatch, Docker startup/execution, response parsing, and MongoDB persistence. Each of 10 requests used a distinct small arithmetic expression. MongoDB history was queried afterward.

All measurements are local single-run observations. They are not throughput benchmarks and do not establish production latency.

## Actual results

Environment:

- Windows 11
- JDK 25.0.1
- Docker Desktop 4.95.0
- Docker Engine 29.8.2
- MongoDB 8.0 in Docker Compose
- Worker image `polyglotmesh-js-worker:day5`

Provider-level benchmark in `mvn verify`:

- Executions: 10
- Successful: 10
- Failed: 0
- Minimum: 9,022 ms
- Median: 10,715.5 ms
- Maximum: 43,183 ms
- Mean: 13,998 ms

One earlier provider benchmark run reported 7,017–8,829 ms with 10 successes and a mean of 7,999.2 ms. It is retained only as an observation, not as a regression target.

Live HTTP benchmark:

- Executions: 10
- Successful: 10
- Failed: 0
- Minimum: 9,129 ms
- Median: 9,379 ms
- Maximum: 11,653 ms
- Mean: 9,597.2 ms
- MongoDB history query: HTTP 200 and one of the 11 persisted records was returned.

MongoDB database status was `CONNECTED`, with history persistence enabled.

Timeout/output observations:

- An infinite guest loop was executed as a guest-time statement-limit case. It returned HTTP 200 with `Execution exceeded the statement limit.`, guest time 7,676 ms, and request duration 11,397 ms.
- An HTTP client request containing `console.log("x".repeat(20000))` reached the 20-second container wait limit and returned HTTP 504 after 20,197 ms. This is measured container/worker timeout evidence, not proof of the guest output-size limit.
- The Docker benchmark's slowest run reached 43,183 ms per provider call but still succeeded; Docker startup and daemon scheduling are therefore observable sources of tail latency.

## Reliability improvements

- Removed the extra one-second response future wait after the process has already completed; worker stdout is now read directly with the existing 128,000-byte bound.
- Added validation for malformed or unexpected worker responses, including null output, missing execution ID, wrong language, missing status, and negative guest timing.
- Malformed, oversized, or failed worker responses now explicitly request container cleanup.
- Timeout and interruption paths continue to destroy the process and request `docker rm --force`.
- Docker `--rm` remains the normal success cleanup mechanism.
- Existing success, guest-error, persistence-failure, and unavailable-worker behavior is preserved.

## Timeout and cleanup behavior

The provider allows 20 seconds for Docker process completion. A timeout forcibly destroys the process, requests forced container removal, waits up to two seconds for process termination, and returns HTTP 504. Thread interruption also destroys the process and requests cleanup while restoring the interrupt flag.

The Docker invocation uses `--rm`, so containers normally disappear when the run process exits successfully. Explicit cleanup is requested for timeout, interruption, malformed response, oversized response, nonzero exit, or a process that remains alive in the `finally` block.

Docker container cleanup success cannot be inferred from application success alone; the implementation requests removal and logs confirmation failures.

## Resource limits

The worker keeps the existing restrictions:

- `--network=none`
- Read-only root filesystem
- `--cap-drop=ALL`
- `--security-opt=no-new-privileges`
- Non-root UID/GID `65534:65534`
- 128 MiB memory
- 0.50 CPU
- 32 process limit
- 16 MiB noexec/nosuid `/tmp`
- 32 MiB Graal resource-cache tmpfs
- 20,000-character source limit
- 128,000-byte worker response bound
- 16,384-byte guest capture bound plus bounded truncation marker
- 20-second container wait limit
- One-million GraalJS statement limit

## Verification

- Backend tests: 34 passed, 0 failures, 0 errors.
- Maven verification: `mvn verify` passed with `BUILD SUCCESS`.
- Frontend tests: 6 test files passed, 24 tests passed.
- Frontend production build: passed TypeScript checking and Vite build.
- Docker Compose configuration: passed `docker compose config --quiet`.
- Git whitespace validation: passed.
- Docker live worker benchmark: 10/10 successful.
- Docker/Mongo live HTTP sample: 10/10 successful with HTTP history persistence verified.

The Docker live benchmark and HTTP benchmark are runtime observations, not unit-test behavior guarantees.

## Environment limitations

- Measurements used one developer Docker Desktop/WSL2 environment and one warm or partially warmed local worker image.
- No sustained-load, concurrency, percentile, or throughput measurement was performed.
- Guest execution time is available for some responses, but container startup and guest time cannot be derived from every run.
- The `console.log("x".repeat(20000))` 504 result may include local Docker scheduling or startup variability and is not a stable output-boundary threshold.
- Automated tests verify cleanup requests with fake processes; live daemon cleanup was not enumerated across every failure state.
- MongoDB was a healthy local Docker Compose service, but replication, TLS, backup, and production availability were not tested.

## Remaining risks

- Docker startup dominates total latency in the observed runs; no separate container-image or runtime optimization is established.
- The mutable `polyglotmesh-js-worker:day5` tag should be replaced or accompanied by a digest in hardened deployments.
- Tail latency varied substantially, so concurrency and repeated cold-start behavior remain unknown.
- Retries are not idempotent: a client retry can execute the guest source again.
- The 20-second container timeout and the Graal statement limit are different enforcement paths; a 504 means container wait exceeded 20 seconds, while a guest statement-limit response is normally a guest `ERROR`.
- MongoDB persistence is synchronous; persistence failure prevents the API from returning a successful unsaved execution result.
