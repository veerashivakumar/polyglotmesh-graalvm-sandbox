# PolyglotMesh technical guide

This guide describes the code that exists in this repository. PolyglotMesh is a small runtime sandbox prototype, not a general purpose cloud execution service.

## 1. What the project does

PolyglotMesh accepts JavaScript source in a React studio, sends it to a Spring Boot WebFlux API, and by default runs it in a short lived Docker worker. The worker evaluates JavaScript with the GraalVM Polyglot API and returns bounded output and status. The backend stores completed execution records in MongoDB so the studio can show history after a page or backend restart.

## 2. Why it exists

Programs written in different languages often need a common host application. This project demonstrates how a Java service can inspect language support, execute guest code behind a process boundary, and present the results in a browser. The current production path executes JavaScript only; Python and Ruby are not available through the API.

## 3. GraalVM and the Polyglot API

GraalVM is a Java runtime and set of language tools. The Polyglot API lets a Java host discover language engines and create contexts to evaluate guest-language code. This repository includes the Polyglot API and the GraalJS Community runtime as Maven dependencies. It currently runs on Oracle JDK 25 with a fallback runtime; it is not running on a GraalVM JDK distribution, and runtime compilation is not enabled in this setup.

A **Polyglot Context** is the environment in which guest code runs. The runtime capability service initializes candidate languages in short lived contexts. The worker creates a separate context for each JavaScript request. A **guest language** is a language evaluated by the Java host; JavaScript is the included guest language. Python and Ruby are reported as unavailable because their production runtime artifacts are not included.

## 4. Why JavaScript uses Docker

In the default configuration, the backend launches a one-shot `polyglotmesh-js-worker:day5` container for each request. Docker adds an operating-system process boundary around guest execution. The configured invocation disables networking, mounts the root filesystem read-only, drops Linux capabilities, enables `no-new-privileges`, runs as UID/GID 65534, limits memory, CPU, and process count, and provides bounded temporary filesystems. The worker also restricts host access, IO, environment access, native access, process creation, and guest threads in its Polyglot Context. Source, output, statements, and execution time are bounded.

These controls describe the implementation and tested Docker Desktop configuration; they are not a claim of a formal security audit. The explicit `EXECUTION_PROVIDER=in-process` development option does not provide OS process isolation. The API does not silently fall back to it when Docker fails.

## 5. Backend and REST APIs

Spring Boot starts the Java application and wires its controllers and services. WebFlux serves reactive HTTP endpoints. REST APIs let the browser and other clients use those endpoints with HTTP requests and JSON. The current endpoints include:

- `GET /api/health` for application reachability.
- `GET /api/runtime/capabilities` for initialized runtime and language status.
- `POST /api/executions` to execute JavaScript.
- `GET /api/executions` and `GET /api/executions/{id}` for saved history.
- `DELETE /api/executions/{id}` to delete one history item.
- `GET /api/database/status` for a live MongoDB ping.

The health endpoint does not prove Docker, the worker image, or MongoDB is ready. Those dependencies have their own checks or visible error states.

## 6. MongoDB persistence

Spring Data MongoDB stores execution ID, language, status, completion time, duration, bounded output, guest error, and submitted source in the `executions` collection. The backend uses `MONGODB_URI`; local Docker Compose provides MongoDB with a named volume. The database status view performs a real ping and reports disconnected when that ping fails. History survives a backend restart while MongoDB and its data volume remain available. Delete history items individually; `docker compose down -v` deletes the database volume and its records.

## 7. Frontend and visualization

React renders the five-window studio. TypeScript defines API request and response shapes and catches malformed responses at the frontend boundary. The frontend uses `VITE_API_BASE_URL` (default `http://localhost:8080`) for health, capability, execution, database, and history requests. Vite serves the development frontend at `http://localhost:5173`; the backend permits that origin by default. The UI displays real API errors instead of replacing them with mock success values.

Three.js renders the interactive crystal in the Runtime Hub. It is a visual element; it does not represent runtime health or benchmark data.

## 8. Execution and history flow

1. The IDE sends JavaScript source to `POST /api/executions`.
2. The backend validates it and invokes the configured execution provider.
3. The Docker provider passes a bounded request to the worker and receives structured output.
4. The backend saves the result to MongoDB and returns the execution response.
5. The studio refreshes paged history; a user can reopen source or delete an individual record.

An infrastructure failure is returned as an API error; it is not presented as successful execution. The browser's execution duration comes from the API and includes context setup and cleanup.

## 9. Current limitations and future scope

- Only JavaScript is executable in the default production API.
- Docker Engine and the locally built worker image are required for default execution.
- The project has no measured zero-copy, latency, or memory benchmark dataset.
- The current setup uses GraalJS 24.1.2 on Oracle JDK 25 with a fallback runtime, not an optimizing GraalVM distribution.
- There is no authentication, rate limiting, durable job queue, or customized seccomp/AppArmor policy.
- The frontend uses a fixed development API origin by default; deployment-specific configuration is still required for production hosting.

Possible future work includes a verified runtime compatibility upgrade, authentication and rate limiting, operational readiness reporting for Docker, and measured performance experiments. These are proposals, not implemented features.
