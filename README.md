# PolyglotMesh

PolyglotMesh is a controlled GraalVM multi-language runtime sandbox for Java, JavaScript, Python and Ruby education and demonstration. It combines a Java 25 Spring Boot WebFlux API, Docker-isolated guest workers, fixed same-JVM GraalJS/GraalPy demonstrations, MongoDB persistence and a React/Monaco five-window IDE.

## Objectives

- Execute JavaScript and Python both in-process and in Docker.
- Execute Ruby through an isolated Docker worker.
- Demonstrate direct Java `HashMap` interoperability with GraalPy.
- Persist execution history and named scripts in MongoDB.
- Process an approved MongoDB dataset through a fixed GraalPy workflow.
- Make sandbox boundaries and benchmark limitations explicit.

## Architecture

- `backend/` is a Java 25 Spring Boot WebFlux service with health, runtime capability, and isolated JavaScript/Python/Ruby execution APIs.
- `frontend/` is a React and TypeScript recreation of the five-window light studio reference: Runtime Hub, Polyglot IDE, Sandbox Isolation, Zero-Copy Audit, and MongoDB Integration. Its centralized API clients provide live health/runtime data and real JavaScript, Python, and Ruby execution results.
- `docs/` contains the architecture and API contract.

## Requirements

- JDK 25 and Maven 3.9+
- Node.js 20.19+ and npm
- A GraalVM distribution is not required; Maven resolves the JavaScript runtime and the Python runtime is packaged in its own pinned Docker image.

## Local development

In a PowerShell terminal at the repository root, dot-source `scripts/setup-polyglotmesh-env.ps1` before running Maven. This configures Java 25 and the project-specific Maven cache for the current terminal only, checks that the cache is writable, and confirms Maven uses it. For each new terminal, run:

```powershell
. .\scripts\setup-polyglotmesh-env.ps1
java -version
javac -version
mvn.cmd -version
```

If PowerShell blocks the local script under the current execution policy, allow scripts for that process only and then dot-source it:

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
. .\scripts\setup-polyglotmesh-env.ps1
```

Then, from `backend/`, run `mvn.cmd spring-boot:run`. Maven uses `C:\Users\veera\.m2\repository-polyglotmesh`; the script does not permanently change Windows environment variables or Maven settings. The service listens on port 8080 and binds to `127.0.0.1` by default. Set `SERVER_PORT` or `SERVER_ADDRESS` deliberately to change the listener and `FRONTEND_ORIGIN` to change the allowed browser origin (default `http://localhost:5173`).

From `frontend/`, run `npm ci` and `npm run dev`. Copy `.env.example` to `.env.local` and set `VITE_API_BASE_URL` if the backend is not at `http://localhost:8080`.

## API

`GET /api/health` checks HTTP application reachability. `GET /api/runtime/capabilities` reports runtime initialization and detected guest languages. Execution history is saved to MongoDB; see [docs/api.md](docs/api.md).

Core endpoints include:

- `POST /api/executions`
- `GET /api/executions`
- `DELETE /api/executions/{id}`
- `GET /api/scripts`
- `POST /api/scripts`
- `PUT /api/scripts/{id}`
- `DELETE /api/scripts/{id}`
- `GET /api/interop/hashmap-python`
- `GET /api/data-binding/datasets`
- `GET /api/data-binding/execute`
- `GET /api/benchmarks/comparison`

## Checks

In `backend/`, run `mvn test` and `mvn package`. In `frontend/`, run `npm test` and `npm run build`.

The Java 25 and GraalVM component compatibility decision, including the tested-but-too-slow embedded GraalPy prototype and the selected standalone worker, is recorded in [ADR-001](docs/decisions/ADR-001-graalvm-java25-compatibility.md).

The runtime capability endpoint verifies each guest worker by executing a small program and reports a language as `AVAILABLE` only when that check returns the expected output. Ruby uses the separately pinned Ruby worker image; Java remains the host language rather than a supported guest.

The backend starts without MongoDB and defaults to `mongodb://localhost:27017/polyglotmesh`; history and database status report storage unavailability rather than treating it as empty. For the authenticated Compose database, copy `.env.example` to `.env`, replace `MONGO_ROOT_PASSWORD`, start `docker compose up -d mongodb`, and set the backend's `MONGODB_URI` to `mongodb://polyglotmesh:<your-password>@localhost:27017/polyglotmesh?authSource=admin`. MongoDB is published on loopback only by default. Stop it with `docker compose down` (add `-v` only when you intend to delete its data volume). `MONGODB_IMAGE`, `MONGO_PORT`, `MONGO_ROOT_USERNAME`, and `MONGO_ROOT_PASSWORD` configure Compose. Do not submit credentials or other secrets in source; submitted source code, outputs, and error details are retained in execution history until individual records are deleted.

For the complete Docker, MongoDB, history-restart, and delete demonstration, follow the [mid-review end-to-end runbook](docs/mid-review-demo.md#end-to-end-docker-mongodb-and-history-runbook). The runbook records the Day 13 automated checks and live integration results, including the Docker context troubleshooting observed on this machine.

Docker execution requires a running Docker daemon and worker images for JavaScript, Python, and Ruby. Build them from the repository root; the JavaScript, Python, and Ruby image references are independently configurable. The Python image uses the pinned official GraalPy Community standalone runtime and the Ruby image pins an official Ruby base by digest. See [docs/architecture.md](docs/architecture.md) for build commands, restrictions, and verification limits. Set `EXECUTION_PROVIDER=in-process` only for explicit local development; it supports JavaScript and fixed GraalPy interoperability/data-binding workflows and has no OS process isolation.

The Runtime Hub displays worker capabilities verified by executing a small guest program. The isolation window describes configured worker controls and distinguishes Docker execution from in-process contexts. Zero-copy measurement is not implemented; worker test timings do not establish zero-copy performance. The IDE executes JavaScript, Python, and Ruby through the real API and reloads persisted history from MongoDB; the Database Integration window shows a live backend ping result. Java source-code execution is not supported; Java is the host language.

Security posture, access-control limitations, verification status, and production hardening requirements are documented in [docs/security.md](docs/security.md). The API currently has no authentication or authorization; keep it local and controlled.

Additional documentation:

- [Architecture](docs/architecture.md)
- [Deployment](docs/deployment.md)
- [API contract](docs/api.md)
- [Testing](docs/testing.md)
- [Security](docs/security.md)
- [Final PDF compliance report](docs/final-pdf-compliance-report.md)
- [Known limitations](docs/known-limitations.md)
