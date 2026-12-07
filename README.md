# PolyglotMesh

PolyglotMesh is a sandbox foundation for exploring a multi-language runtime. The backend embeds GraalVM Polyglot, reports runtime capabilities, and defaults to one-shot Docker worker execution for JavaScript. Python and Ruby execution and Monaco Editor are not implemented.

## Architecture

- `backend/` is a Java 25 Spring Boot WebFlux service with health, runtime capability, and JavaScript execution APIs.
- `frontend/` is a React and TypeScript recreation of the five-window light studio reference: Runtime Hub, Polyglot IDE, Sandbox Isolation, Zero-Copy Audit, and MongoDB Integration. Its centralized API clients provide live health/runtime data and real JavaScript execution results.
- `docs/` contains the architecture and API contract.

## Requirements

- JDK 25 and Maven 3.9+
- Node.js 20.19+ and npm
- GraalVM installation is not required for the embedded JavaScript Community engine; Maven resolves its runtime artifacts.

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

## Checks

In `backend/`, run `mvn test` and `mvn package`. In `frontend/`, run `npm test` and `npm run build`.

The current Java 25 and GraalVM 24.1.2 compatibility findings, including the provisional recommendation for future Python work, are recorded in [ADR-001](docs/decisions/ADR-001-graalvm-java25-compatibility.md). Dependencies remain unchanged pending a tested compatibility decision.

Runtime capability detection remains separate from execution. Only JavaScript is currently executable; Python and Ruby are reported as unavailable until their implementations are installed and initialized.

Start local MongoDB with `Copy-Item .env.example .env`, replace `MONGO_ROOT_PASSWORD` in `.env` with a local password, then run `docker compose up -d mongodb` from the repository root. MongoDB is published on loopback only by default. In the backend PowerShell terminal, set `$env:MONGODB_URI='mongodb://polyglotmesh:<your-password>@localhost:27017/polyglotmesh?authSource=admin'` before starting Spring Boot; the backend requires this setting and has no unauthenticated URI fallback. Stop MongoDB with `docker compose down` (add `-v` only when you intend to delete its data volume). `MONGODB_URI` controls the connection; `MONGODB_IMAGE`, `MONGO_PORT`, `MONGO_ROOT_USERNAME`, and `MONGO_ROOT_PASSWORD` configure the Compose service. Do not submit credentials or other secrets in source; submitted source code, outputs, and error details are retained in execution history until individual records are deleted.

For the complete Docker, MongoDB, history-restart, and delete demonstration, follow the [mid-review end-to-end runbook](docs/mid-review-demo.md#end-to-end-docker-mongodb-and-history-runbook). The runbook records the Day 13 automated checks and live integration results, including the Docker context troubleshooting observed on this machine.

Docker execution requires a running Docker daemon and the `polyglotmesh-js-worker:day5` image by default; `WORKER_IMAGE` can select another reference. See [docs/architecture.md](docs/architecture.md) for the worker build command, restrictions, and verification limits. Set `EXECUTION_PROVIDER=in-process` only for explicit local development; this mode has no OS process isolation.

The Runtime Hub displays live backend capabilities. The isolation window describes configured worker controls and distinguishes Docker execution from in-process contexts. Benchmark figures remain unmeasured. The IDE executes JavaScript through the real API and reloads persisted history from MongoDB; the Database Integration window shows a live backend ping result.

Security posture, access-control limitations, verification status, and production hardening requirements are documented in [docs/security.md](docs/security.md). The API currently has no authentication or authorization; keep it local and controlled.
