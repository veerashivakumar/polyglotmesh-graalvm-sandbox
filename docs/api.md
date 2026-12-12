# API contract

## `GET /api/health`

Returns HTTP `200` and `application/json` when the backend is serving requests.

```json
{
  "service": "PolyglotMesh",
  "status": "UP",
  "timestamp": "2026-11-16T12:00:00Z"
}
```

`timestamp` is generated per request as an ISO-8601 UTC instant. The endpoint checks application reachability only. Unexpected server errors use HTTP `500` and a generic JSON body; internal exception messages are not returned. By default the backend binds to `127.0.0.1`; set `SERVER_ADDRESS` explicitly for a different deployment boundary.

## `GET /api/runtime/capabilities`

Returns HTTP `200` after checking the embedded runtime and probing each Docker execution worker. A successful request can report `status: UNAVAILABLE`; that means embedded runtime initialization failed. Docker-backed languages are still probed independently. A language is `AVAILABLE` only if a real worker execution returns the expected output. Guest languages are reported individually as `AVAILABLE`, `NOT_INSTALLED`, `INITIALIZATION_FAILED`, or `NOT_CHECKED`. Worker startup or execution failures produce `INITIALIZATION_FAILED` with a diagnostic; they are not reported as available.

The response includes the running runtime name/version, host Java version, overall embedded-runtime status, diagnostics, and one live status per language. The endpoint starts one-shot workers, so it may take longer than the health endpoint. If runtime initialization fails, the endpoint remains available and returns `status: UNAVAILABLE`; detailed exceptions are logged server-side. Python and Ruby use separate standalone workers rather than embedded guest languages. Never assume a sample status: only the current response from this endpoint reflects worker availability.

## `POST /api/executions`

Executes JavaScript, Python, or Ruby in a one-shot Docker worker by default. Accepted language identifiers are `javascript`, `js`, `python`, and `ruby`. A missing, null, malformed, unsupported, or invalid request receives HTTP `400`. Source longer than 20,000 characters or a request body exceeding the 64 KiB WebFlux codec limit receives HTTP `413`. Docker/worker unavailability returns HTTP `503`; worker startup failures return `502`; a worker exceeding the 20-second wall-clock deadline returns `504`. The backend never switches to in-process execution after these failures. Set `EXECUTION_PROVIDER=in-process` explicitly to use development-only embedded GraalJS/GraalPy contexts. Ruby requests remain unavailable in-process and must use Docker mode. No Docker fallback occurs after an in-process failure.

Request:

```json
{ "language": "javascript", "code": "const price = 100; console.log(price * 2);" }
```

Python request:

```json
{ "language": "python", "code": "print(6 * 7)" }
```

Ruby request:

```json
{ "language": "ruby", "code": "puts 6 * 7" }
```

Successful guest evaluation returns HTTP `200` with a server-generated execution ID, the normalized language, actual worker status and output, guest error or `null`, standard error or `null`, and actual execution duration. Guest syntax and runtime errors also return HTTP `200` with `status: ERROR`; infrastructure and request errors use HTTP error statuses. `executionTimeMs` is the runtime's reported execution duration, not total HTTP latency: it includes JavaScript context setup/cleanup, while Python and Ruby report source evaluation time inside their standalone workers. Docker image startup and API persistence add additional latency.

In Docker mode, the response is serialized through worker stdin/stdout. JavaScript, Python, and Ruby use separate images; `WORKER_IMAGE`, `PYTHON_WORKER_IMAGE`, and `RUBY_WORKER_IMAGE` configure them. A language reports `AVAILABLE` only when its configured image is built and its probe succeeds. The Python image uses the official GraalPy Community standalone native runtime; Ruby uses an official Ruby runtime. Worker restrictions are described in `docs/architecture.md`.

The Studio results inspector displays status, captured output, standard error, guest error, language, duration, and execution ID. It distinguishes guest errors from HTTP infrastructure failures. Output can be copied when present. The backend saves completed guest results and their submitted source code to MongoDB before returning success; when persistence fails, the request returns HTTP 503 rather than claiming a saved result. The guest code may already have executed when this 503 is returned, so a client retry can execute it again. The API does not automatically retry guest execution.

## `GET /api/executions?page=0&size=20`

Returns persisted execution records sorted newest first. Page is zero-based and must be 0–10,000; size must be 1–100. Each item includes the submitted source code, output, standard error when available, guest error, status, timestamp, execution duration, language, and ID. MongoDB failures return HTTP `503`; an empty `items` array is returned only after a successful history query.

## `GET /api/executions/{id}`

Returns one persisted record, HTTP `400` for a malformed UUID, HTTP `404` when absent, or `503` when MongoDB is unavailable.

## `DELETE /api/executions/{id}`

Deletes one record and returns HTTP `204`; malformed UUIDs return `400`, absent IDs return `404`. There is intentionally no bulk clear endpoint.

## Named scripts

`GET /api/scripts` lists saved JavaScript, Python, and Ruby scripts newest first. `POST /api/scripts` creates a named script; `PUT /api/scripts/{id}` updates an existing script; and `DELETE /api/scripts/{id}` removes it. Script names are 1–80 characters, source is 1–20,000 characters, and only JavaScript, Python, and Ruby are accepted. List, create, update, and delete failures caused by MongoDB availability return HTTP `503`.

Create and update requests use `sourceCode`:

```json
{
  "name": "pricing example",
  "language": "javascript",
  "sourceCode": "console.log(42)"
}
```

## `GET /api/database/status`

Runs a MongoDB ping and returns `status: CONNECTED` with the database name only when the ping succeeds; unavailable MongoDB returns `DISCONNECTED` and a generic error. `historyPersistenceEnabled` is `null` when the ping succeeds because a ping does not verify repository reads or writes; it is `false` when MongoDB is unreachable. The HTTP endpoint itself remains available to report a disconnected database. Execution history is only confirmed saved when `POST /api/executions` returns successfully; that endpoint returns HTTP `503` if its repository save fails.

## Access control

The API currently has no authentication or authorization. Its default bind address is loopback, and CORS permits one configured browser origin, but neither control authenticates clients. Do not expose it to untrusted or network clients without a separately configured authenticated and authorized gateway. Execution history includes submitted source and output. See [security.md](security.md).

## Same-JVM interoperability

`GET /api/interop/hashmap-python` runs a fixed GraalPy 25.1.3 demonstration. Java creates a `HashMap`, passes it as a Polyglot binding, GraalPy updates `finalPrice`, and Java verifies the mutated result. This is direct Polyglot host-object interoperability, not JSON or REST transfer.

## Approved MongoDB data binding

`GET /api/data-binding/datasets` lists approved dataset IDs. `GET /api/data-binding/execute?dataset=standard-pricing` retrieves the `approved_pricing_records` collection through Spring Data/MongoTemplate and passes host rows to a fixed GraalPy transformation. It does not accept arbitrary MongoDB shell/JavaScript queries. The collection is safe sample data and is seeded only when empty.

## Benchmarks

`GET /api/benchmarks/comparison` runs warm-up and measured iterations for active-provider JavaScript execution, in-process GraalJS when available, and a loopback HTTP mock baseline. Results include median, P95, minimum, maximum, mean, cold-start and provider-reported guest duration. `GET /api/benchmarks/baseline` is the traditional loopback REST operation used by the benchmark. The endpoint does not claim zero-copy or memory equality.
