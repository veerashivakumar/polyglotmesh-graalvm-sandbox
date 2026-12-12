# PolyglotMesh security posture

## Scope and trust boundaries

PolyglotMesh is a controlled local demonstration and development application, not a public code-execution service. JavaScript, Python, and Ruby submitted through the browser or API are untrusted. The browser, backend, Docker daemon/host, worker image, and MongoDB are separate trust zones:

- The React app treats source and execution output as text. It has no embedded credentials.
- The Spring Boot API validates execution inputs and starts the worker. By default it listens only on `127.0.0.1`; operators can override this with `SERVER_ADDRESS`.
- Docker and its host kernel enforce the worker's process and resource boundary. The daemon and host remain trusted infrastructure.
- MongoDB stores submitted source, output, errors, and execution metadata. Anyone with database or API access may be able to read sensitive execution history.

The API currently has **no authentication, authorization, per-user history isolation, or rate limiting**. CORS is a browser policy, not an access-control mechanism. Localhost binding reduces accidental LAN exposure by default, but an operator who binds the API to a network interface must put it behind an authenticated, authorized, rate-limited gateway before use by untrusted clients. Do not deploy it as a public execution service.

## Implemented controls

- The default execution provider starts one Docker worker per request; Docker startup/worker errors fail as HTTP errors and do not fall back to in-process execution.
- The worker gets JSON via stdin and returns bounded JSON via stdout. Guest code does not receive application environment variables, host mounts, or a Docker socket.
- Each Docker worker requests `--network=none`, a read-only root filesystem, all Linux capabilities dropped, `no-new-privileges`, UID/GID `65534`, 128 MiB memory, 0.50 CPU, 32 processes, and a 16 MiB noexec/nosuid `/tmp`. The JavaScript container also receives a 32 MiB worker-owned Graal resource-cache tmpfs. Docker's default seccomp profile is not explicitly overridden. No project directory, host filesystem, or Docker socket is mounted.
- The backend bounds source to 20,000 characters, request-body buffering to 64 KiB, worker response data to 128,000 bytes (including JSON escaping), and worker execution to 20 seconds. Both worker adapters cap guest output at 16 KiB. JavaScript additionally uses a one-million statement limit. History pages are limited to 100 records and page offsets to page 10,000.
- GraalJS contexts disable host access and class lookup, IO, environment access, native access, process/thread creation, and polyglot access. The in-process GraalPy provider is limited to fixed interoperability/data-binding workflows and uses restricted host access. Docker GraalPy and Ruby workers use standalone runtimes, not Polyglot Contexts: guests can inspect files baked into their isolated images, but cannot write to the read-only root or reach host files. Network access is disabled. The `in-process` provider is development-only without an OS process boundary.
- Python does not have a language-level process-creation prohibition; any child processes remain inside the container and subject to its 32-process limit, UID, capabilities, filesystem, network, CPU, memory, and wall-clock controls.
- Completed records are validated before persistence. MongoDB defaults to an unauthenticated localhost URI so the API can still start and report storage outages; configure `MONGODB_URI` for authenticated or remote databases. The sample `.env.example` contains placeholders, not production credentials. Mongo client connection/read timeouts are bounded. The Compose MongoDB port is bound to loopback.
- CORS allows one configured origin and only the methods/headers needed by the app. Internal exception text is omitted from unexpected-error responses; database and worker errors returned to clients use generic messages.
- A failed history write returns HTTP 503 rather than reporting a saved result. A guest execution may already have run before that persistence error, so clients must not assume a 503 means the guest did not execute and automatic retries are not performed.
- Frontend dependencies are pinned to the exact versions already recorded in the tracked lockfile. User source and output are rendered as React text, not injected HTML.

## Verification status

### Tested

- Backend tests cover request validation, persisted-record bounds/identifiers, history pagination and Mongo failure mapping, error redaction, CORS allow/deny behavior, JavaScript guest host/IO restrictions, Python output bounds/errors/timeouts and Docker restrictions, worker language protocol, capability probes, and Docker worker timeout/failure/cleanup requests.
- Frontend tests/build validate JavaScript, Python, and Ruby API response handling, capability display, retry states, and UI behavior. The frontend build includes TypeScript checking.
- `docker-compose.yml` was inspected and its port binding is configured to localhost.
- Live 2026-12-12 verification passed JavaScript, Python and Ruby execution, JavaScript statement-limit termination, Python network blocking, HashMap interoperability, MongoDB data binding, script CRUD and execution-history persistence.
- Day 19 verification on 2026-12-10 passed all 47 backend Maven tests, including four real Python worker integration tests; the live JavaScript worker check completed 10/10 executions. All 25 frontend tests and the production TypeScript/build check passed. Live API calls against MongoDB confirmed successful JavaScript and Python capability probes and executions, history retrieval for both languages, and HTTP 400 rejection of Ruby and Java source execution. Temporary verification records were deleted.

### Inspected but not dynamically verified in this environment

- Fresh Day 17 verification reached Docker Engine 29.8.2 and ran 10 live worker containers plus 10 HTTP executions with MongoDB persistence. Container startup and cleanup behavior was observed, but OS-specific network namespaces, seccomp profile enforcement, effective mount layout, and kernel resource accounting were not instrumented directly.
- Day 19 verification used Docker Desktop 29.8.2 and the local MongoDB container, but did not independently instrument effective kernel-level controls such as network namespace configuration, seccomp behavior, or memory accounting.
- The repository's earlier mid-review runbook also records worker restriction probes. Those remain historical evidence for that setup, not a substitute for direct verification on another host or Docker daemon.
- Host firewall rules, MongoDB network reachability outside this Compose configuration, deployed environment variables, TLS termination, and any external proxy/authentication settings are not observable from this repository.

### Known implementation limits

- The JavaScript worker image is built from `backend/Dockerfile.worker` and defaults to the mutable legacy tag `polyglotmesh-js-worker:day5`; `WORKER_IMAGE` can select an alternate tag or digest. The Python image is built from `backend/Dockerfile.python-worker`; its GraalPy Community 25.0.2 base is digest-pinned, but the project-local tag is mutable. JavaScript's Temurin base image is referenced by a mutable tag.
- Python uses GraalPy Community 25.0.2 (Python 3.12.8) standalone, not the backend's embedded GraalVM Polyglot version. Its worker was verified on the current Docker Desktop setup; this does not establish support for arbitrary third-party Python packages or other Docker engines.
- Docker cleanup is requested with `docker rm --force` after timeout/interruption; the backend logs when it cannot confirm that request. No software can guarantee daemon-side cleanup while Docker itself is unavailable.
- Requests are independent executions, not idempotent jobs. A client retry can run the same source again. There is no durable job queue, per-user quota, or concurrency/rate limit.
- History contains source and output in plaintext in MongoDB. MongoDB authentication, encryption at rest, retention, backups, and access controls depend on operator configuration and are not implemented by the application.
- GraalVM Context restrictions are defense in depth, not a substitute for OS/container isolation. The Docker host kernel/daemon and both worker images remain part of the trusted computing base. Both guest languages use the same 128 MiB memory, 0.50 CPU, 32-process, and 20-second worker limits.

## Production hardening required

Before any network-facing or multi-user deployment:

1. Add authentication and authorization, ownership/tenant isolation for history reads/deletes, and request quotas/rate limits. Do not rely on CORS.
2. Terminate TLS at a trusted ingress and restrict backend, Docker daemon, and MongoDB network access. Set `SERVER_ADDRESS` and `FRONTEND_ORIGIN` deliberately.
3. Pin the worker and base images by verified digest, record image provenance/SBOM, and rebuild from an audited supply chain.
4. Evaluate a stricter, explicitly managed seccomp/AppArmor or equivalent policy and verify it against the target runtime.
5. Define history retention, encryption-at-rest, backup, and deletion policies. Treat source, output, and guest errors as potentially sensitive.
6. Add operational controls for concurrency, execution quotas, idempotency, durable job status, and monitored cleanup failures.
7. Test the complete deployment on the actual Docker daemon, host kernel, MongoDB configuration, and network boundary. The checks in this repository do not establish production security.
