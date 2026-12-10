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

Returns HTTP `200` after checking the runtime and probing each supported execution worker. A successful request can report `status: UNAVAILABLE`; that means the capability check worked but runtime initialization did not. A language is `AVAILABLE` only if a real worker execution returns the expected output. Guest languages are reported individually as `AVAILABLE`, `NOT_INSTALLED`, `INITIALIZATION_FAILED`, or `NOT_CHECKED` when the engine could not start. Worker startup or execution failures produce `INITIALIZATION_FAILED` with a diagnostic; they are not reported as available.

```json
{
  "runtimeName": "Interpreted",
  "status": "INITIALIZED",
  "runtimeVersion": "Development Build",
  "hostJavaVersion": "25.0.1",
  "languages": [
    { "id": "js", "displayName": "JavaScript", "status": "AVAILABLE", "diagnostic": null },
    { "id": "python", "displayName": "Python", "status": "AVAILABLE", "diagnostic": null },
    { "id": "ruby", "displayName": "Ruby", "status": "NOT_INSTALLED", "diagnostic": "Language is not installed." }
  ],
  "diagnostic": null
}
```

The runtime name and version and Java version come from the running engine/JVM; language statuses come from actual worker probes. The endpoint starts one-shot workers for both supported languages, so it may take longer than the health endpoint. If runtime initialization fails, the endpoint remains available and returns `status: UNAVAILABLE` with a generic diagnostic; detailed exceptions are logged server-side. Python can report available even though it is not installed in the backend's embedded Polyglot Engine; its separate GraalPy worker must pass its own probe.

## `POST /api/executions`

Executes JavaScript or Python in a one-shot Docker worker by default. Accepted language identifiers are `javascript`, `js`, and `python`. A missing, null, malformed, unsupported, or invalid request receives HTTP `400`. Source longer than 20,000 characters or a request body exceeding the 64 KiB WebFlux codec limit receives HTTP `413`. Docker/worker unavailability returns HTTP `503`; worker startup failures return `502`; a worker exceeding the 20-second wall-clock deadline returns `504`. The backend never switches to in-process execution after these failures. Set `EXECUTION_PROVIDER=in-process` explicitly to use the development-only embedded JavaScript provider; Python requests are unavailable in that mode.

Request:

```json
{ "language": "javascript", "code": "const price = 100; console.log(price * 2);" }
```

Python request:

```json
{ "language": "python", "code": "print(6 * 7)" }
```

Successful guest evaluation returns HTTP `200`:

```json
{
  "executionId": "generated-uuid",
  "language": "javascript",
  "status": "SUCCESS",
  "output": "200",
  "error": null,
  "executionTimeMs": 18
}
```

Guest syntax and runtime errors return HTTP `200` with `status: ERROR`, captured output, and a short guest error message. The response language is `javascript` or `python`. Infrastructure and request errors use HTTP error statuses. `executionTimeMs` is the runtime's reported execution duration, not total HTTP latency: it includes JavaScript context setup/cleanup, while Python reports source evaluation time inside its standalone worker. Docker image startup and API persistence add additional latency.

In Docker mode, the response is serialized through worker stdin/stdout and retains the response fields for both languages. JavaScript and Python use different images. `WORKER_IMAGE` configures the JavaScript worker and `PYTHON_WORKER_IMAGE` configures the Python worker; both must be built and usable for both languages to report `AVAILABLE`. The Python image uses the official GraalPy Community standalone native runtime, independent of the embedded JavaScript Polyglot component version. Worker restrictions are described in `docs/architecture.md`.

The Studio results inspector displays the response's status, captured output, guest error, language, elapsed time, and execution ID. It distinguishes guest errors from HTTP infrastructure failures and maps worker unavailability, worker startup failure, runtime unavailability, timeout, network failure, and unexpected response shapes to separate user-facing states. Server error bodies are not shown verbatim. Output can be copied when present. The backend saves completed guest results and their submitted source code to MongoDB before returning success; when persistence fails, the request returns HTTP 503 rather than claiming a saved result. The guest code may already have executed when this 503 is returned, so a client retry can execute it again. The API does not automatically retry guest execution.

## `GET /api/executions?page=0&size=20`

Returns persisted execution records sorted newest first. Page is zero-based and must be 0–10,000; size must be 1–100. Each item includes the submitted source code, output, error, status, timestamp, execution duration, language, and ID.

## `GET /api/executions/{id}`

Returns one persisted record, HTTP `400` for a malformed UUID, HTTP `404` when absent, or `503` when MongoDB is unavailable.

## `DELETE /api/executions/{id}`

Deletes one record and returns HTTP `204`; malformed UUIDs return `400`, absent IDs return `404`. There is intentionally no bulk clear endpoint.

## `GET /api/database/status`

Runs a MongoDB ping and returns `status: CONNECTED` with the database name only when the ping succeeds; unavailable MongoDB returns `DISCONNECTED` and a generic error. `historyPersistenceEnabled` is `null` when the ping succeeds because a ping does not verify repository reads or writes; it is `false` when MongoDB is unreachable. The HTTP endpoint itself remains available to report a disconnected database. Execution history is only confirmed saved when `POST /api/executions` returns successfully; that endpoint returns HTTP `503` if its repository save fails.

## Access control

The API currently has no authentication or authorization. Its default bind address is loopback, and CORS permits one configured browser origin, but neither control authenticates clients. Do not expose it to untrusted or network clients without a separately configured authenticated and authorized gateway. Execution history includes submitted source and output. See [security.md](security.md).
