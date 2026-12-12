# PolyglotMesh technical guide

This guide describes the code that exists in this repository. PolyglotMesh is a small runtime sandbox prototype, not a general purpose cloud execution service.

## 1. What the project does

The IDE supports JavaScript, Python and Ruby execution: it sends source from the React studio to a Spring Boot WebFlux API, which by default runs it in a short-lived Docker worker. JavaScript and Python also have fixed in-process GraalVM paths. Ruby and arbitrary Java guest source remain outside the in-process provider. Results and bounded status are returned and execution records are stored in MongoDB.

## 2. Why it exists

Programs written in different languages often need a common host application. This project demonstrates how a Java service can inspect language support, execute guest code behind a process boundary, and present results in a browser. JavaScript and Python are supported through Docker and fixed in-process GraalVM paths; Ruby is supported through Docker. Java is the Spring Boot host language, not arbitrary guest source.

## 3. GraalVM and the Polyglot API

GraalVM is a Java runtime and set of language tools. The Polyglot API lets a Java host discover language engines and create contexts to evaluate guest-language code. This repository includes the Polyglot API and GraalJS Community runtime 24.1.2 as Maven dependencies. Python is not embedded in that JVM: its Docker worker uses the pinned GraalPy Community standalone 25.0.2 image (Python 3.12.8). The backend runs on Oracle JDK 25 with a fallback runtime; runtime compilation is not enabled in this setup.

A **Polyglot Context** is the environment in which guest code runs. JavaScript uses a separate restricted context for each request. Python runs in the separate GraalPy executable rather than the backend Polyglot Engine. Runtime capabilities verify supported workers by executing a small program and checking its actual output. Ruby is reported as not installed.

## 4. Why execution uses Docker

In the default configuration, the backend launches a one-shot `polyglotmesh-js-worker:day5` container for JavaScript or `polyglotmesh-python-worker:day19` for Python. Docker adds an operating-system process boundary around guest execution. Both invocations disable networking, mount the root filesystem read-only, drop Linux capabilities, enable `no-new-privileges`, run as UID/GID 65534, and limit memory, CPU, process count, and execution time. JavaScript additionally uses a restricted Polyglot Context; Python uses OS-level container controls and cannot write to the root filesystem or reach host mounts. See [architecture.md](architecture.md) and [security.md](security.md) for precise restrictions and caveats.

These controls describe the implementation and tested Docker Desktop configuration; they are not a claim of a formal security audit. The explicit `EXECUTION_PROVIDER=in-process` development option does not provide OS process isolation. The API does not silently fall back to it when Docker fails.

## 5. Backend and REST APIs

Spring Boot starts the Java application and wires its controllers and services. WebFlux serves reactive HTTP endpoints. REST APIs let the browser and other clients use those endpoints with HTTP requests and JSON. The current endpoints include:

- `GET /api/health` for application reachability.
- `GET /api/runtime/capabilities` for initialized runtime and language status.
- `POST /api/executions` to execute JavaScript or Python.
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

1. The IDE sends JavaScript or Python source to `POST /api/executions`.
2. The backend validates the requested guest language and routes it to the matching worker image.
3. The Docker provider passes a bounded request to the worker and receives structured output.
4. The backend saves the result to MongoDB and returns the execution response.
5. The studio refreshes paged history; a user can reopen source or delete an individual record.

An infrastructure failure is returned as an API error; it is not presented as successful execution. The API's `executionTimeMs` is not total HTTP latency: it includes JavaScript context setup/cleanup, while Python reports source evaluation time inside its worker.

## 9. Current limitations and future scope

- Java guest source execution is unsupported. Ruby is Docker-only.
- Docker Engine and both locally built worker images are required to execute both supported languages.
- No zero-copy performance measurements are available; worker test timings do not establish zero-copy performance.
- The current setup uses GraalJS 24.1.2 on Oracle JDK 25 with a fallback runtime, not an optimizing GraalVM distribution.
- There is no authentication, rate limiting, durable job queue, or customized seccomp/AppArmor policy.
- The frontend uses a fixed development API origin by default; deployment-specific configuration is still required for production hosting.

Possible future work includes a verified runtime compatibility upgrade, authentication and rate limiting, operational readiness reporting for Docker, and measured performance experiments. These are proposals, not implemented features.
