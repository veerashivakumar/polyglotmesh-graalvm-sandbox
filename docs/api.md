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

Returns HTTP `200` with the most recently initialized runtime capability snapshot. A successful request can report `status: UNAVAILABLE`; that means the capability check worked but runtime initialization did not. Guest languages are reported individually as `AVAILABLE`, `NOT_INSTALLED`, `INITIALIZATION_FAILED`, or `NOT_CHECKED` when the engine could not start.

```json
{
  "runtimeName": "Interpreted",
  "status": "INITIALIZED",
  "runtimeVersion": "Development Build",
  "hostJavaVersion": "21.0.8",
  "languages": [
    { "id": "js", "displayName": "JavaScript", "status": "AVAILABLE", "diagnostic": null },
    { "id": "python", "displayName": "Python", "status": "NOT_INSTALLED", "diagnostic": "Language is not installed." },
    { "id": "ruby", "displayName": "Ruby", "status": "NOT_INSTALLED", "diagnostic": "Language is not installed." }
  ],
  "diagnostic": null
}
```

The runtime name and version, Java version, and language statuses come from the running engine and JVM. If runtime initialization fails, the endpoint remains available and returns `status: UNAVAILABLE` with a generic diagnostic; detailed exceptions are logged server-side.

## `POST /api/executions`

Executes JavaScript in a one-shot Docker worker by default. The only accepted language identifiers are `javascript` and `js`. A missing, null, malformed, or invalid request receives HTTP `400`. Source longer than 20,000 characters or a request body exceeding the 64 KiB WebFlux codec limit receives HTTP `413`. Docker/worker unavailability returns HTTP `503`; worker startup failures return `502`; a worker exceeding the 20-second wall-clock deadline returns `504`. The backend never switches to in-process execution after these failures. Set `EXECUTION_PROVIDER=in-process` explicitly to use the development-only embedded provider.

Request:

```json
{ "language": "javascript", "code": "const price = 100; console.log(price * 2);" }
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

Guest syntax and runtime errors return HTTP `200` with `status: ERROR`, captured output, and a short guest error message. Infrastructure and request errors use HTTP error statuses. The elapsed time includes context construction, guest execution, and cleanup; it is not a measure of guest computation alone.

In Docker mode, the response is serialized through worker stdin/stdout and retains the Day 4 response fields. The worker image and configured Docker restrictions are described in `docs/architecture.md`. During the 2026-12-02 Day 12 check, the Docker CLI was present but the Docker Engine pipe was unavailable, so no live worker execution was verified; see the [end-to-end runbook](mid-review-demo.md#end-to-end-docker-mongodb-and-history-runbook) for the reproducible checks.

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
