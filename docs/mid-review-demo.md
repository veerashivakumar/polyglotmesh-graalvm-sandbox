# PolyglotMesh mid-review demonstration

## Project overview

PolyglotMesh is a Java-hosted polyglot runtime sandbox. The current product demonstrates submitted JavaScript executed by a GraalJS worker. The Spring Boot WebFlux service accepts an execution request and, by default, starts a one-shot Docker worker. The React and Vite frontend recreates the five-window studio reference and uses the service health, runtime capability, and execution APIs.

## Problem statement

Embedding a guest language in a Java application is useful for controlled scripting, but it needs a clear boundary between host and guest and a way to report output and failures. This demonstration shows the existing JavaScript path and its current container controls. The API currently supports JavaScript only.

## Architecture

```mermaid
flowchart LR
  UI[React Studio] -->|GET health and capabilities| API[Spring Boot API]
  UI -->|POST JavaScript source| API
  API -->|one request over stdin| Docker[One-shot Docker worker]
  Docker -->|GraalJS evaluation and JSON response| API
  API -->|actual output, status, duration| UI
```

The UI's runtime capability response describes the runtime detected inside the API process. Docker worker availability is checked when an execution is attempted; the capability endpoint does not report Docker Engine status.

## Technologies used

- Java 25 and Spring Boot WebFlux
- GraalVM Polyglot API with GraalJS Community 24.1.2 in production
- Docker worker image based on Eclipse Temurin 25 JRE
- React, TypeScript, and Vite
- Maven and Vitest

## Current implementation

- `GET /api/health` reports backend health.
- `GET /api/runtime/capabilities` reports runtime and language detection from the API process.
- `POST /api/executions` accepts JavaScript and returns an execution ID, `SUCCESS` or `ERROR`, output, error, and measured execution time.
- Docker is the default execution provider. Each request uses a new container with networking disabled, a read-only root, dropped capabilities, no-new-privileges, memory/CPU/PID limits, a non-root user, and bounded temporary filesystems. Guest contexts also restrict host access and apply a statement limit.
- Studio examples are loaded into the editor without running. Execution history is loaded from MongoDB and can be refreshed, reopened, and deleted.
- Python is not available through the production execution API.
- Zero-Copy Audit has no measured benchmark data. The audit window displays that limitation instead of generated sample results.

## Prerequisites

- Java 25 JDK and Maven 3.9 or newer
- Node.js and npm
- Docker Desktop or Docker Engine running
- The worker image `polyglotmesh-js-worker:day5`

## Start the backend

Follow the [end-to-end runbook](#end-to-end-docker-mongodb-and-history-runbook) to start MongoDB, configure `MONGODB_URI`, build the worker image, and start the backend. The environment setup script must be dot-sourced in each PowerShell terminal before Maven commands. Default API address is `http://localhost:8080`.

## Start the frontend

In another PowerShell session:

```powershell
Set-Location C:\Users\veera\Documents\PolyglotMesh\frontend
npm ci
npm run dev
```

Open the Vite URL, usually `http://localhost:5173`. To use another backend, set `VITE_API_BASE_URL` before starting Vite, for example `$env:VITE_API_BASE_URL = 'http://localhost:8080'`.

## Live demonstration

1. Open the frontend and point out the backend connection indicator.
2. Show the runtime name/version, host Java version, and per-language capability cards. These are live values from the backend API.
3. In Studio Canvas, choose **Simple calculation**. Selection loads code only; it does not execute.
4. Explain that Java hosts the Polyglot API and JavaScript is evaluated as the guest language.
5. Click **Run Code**. The frontend sends the edited source to `POST /api/executions`.
6. When Docker is running and the worker image is present, the API starts a one-shot isolated worker. Show the returned status, output, and API-measured duration.
7. Choose **Execution error** and run it to show a guest error response. The API result has status `ERROR` and includes the worker's error details.
8. Point to the Docker isolation controls described above. The API may return a worker unavailable response if Docker or the image is unavailable; the UI labels that failure and does not present it as successful execution.
9. Explain that GraalPy was exercised experimentally in a separate GraalVM 25.1.3 prototype. It is not integrated into production dependencies, the worker image, or the execution API.

Other selectable examples demonstrate console output, array processing, and JSON transformation. Editing an example and rerunning it is supported.

## End-to-end Docker, MongoDB, and history runbook

This sequence exercises running services. A successful frontend build or backend test alone does not prove that Docker, MongoDB, or the worker is running.

### Prepare MongoDB and the worker

From the repository root, create a local environment file and replace its sample password with a local value. Keep the file private; it is ignored by Git.

```powershell
Copy-Item .env.example .env
# Edit .env and set MONGO_ROOT_PASSWORD to a local password.
docker compose config --quiet
docker compose up -d mongodb
docker compose ps
```

Wait until `mongodb` reports `healthy`. Then prepare and build the worker image from the repository root:

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
. .\scripts\setup-polyglotmesh-env.ps1
mvn.cmd -f backend\pom.xml package
Push-Location backend
mvn.cmd dependency:copy-dependencies -DoutputDirectory=target/dependency
Pop-Location
docker build -f backend/Dockerfile.worker -t polyglotmesh-js-worker:day5 .
```

The worker's security controls are documented in [architecture.md](architecture.md#execution-process-boundary). The backend does not fall back to in-process execution when Docker fails.

### Start the backend and frontend

In a backend PowerShell terminal opened at the repository root, load the Java 25 setup, configure the same credentials as `.env`, and start Spring Boot:

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
. .\scripts\setup-polyglotmesh-env.ps1
$env:MONGODB_URI = 'mongodb://polyglotmesh:<your-password>@localhost:27017/polyglotmesh?authSource=admin'
Push-Location backend
mvn.cmd spring-boot:run
```

Leave this terminal running. In another terminal, run `npm.cmd ci` and `npm.cmd run dev` from `frontend/`. Open the printed Vite URL.

Confirm the database ping reports `CONNECTED`:

```powershell
Invoke-RestMethod http://localhost:8080/api/database/status
```

### Execute, confirm restart persistence, and delete

Run these commands in PowerShell. The example uses a unique marker so the saved record is easy to identify:

```powershell
$body = @{ language = 'javascript'; code = 'console.log("day12-" + (6 * 7));' } | ConvertTo-Json
$created = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/executions -ContentType 'application/json' -Body $body
$created
$recordId = $created.executionId
Invoke-RestMethod "http://localhost:8080/api/executions/$recordId"
Invoke-RestMethod 'http://localhost:8080/api/executions?page=0&size=20'
```

Confirm the execution response has output `day12-42`, status `SUCCESS`, and an execution ID. The history record should contain the source, output, status, duration, and timestamp. In the IDE, refresh history and reopen that record.

Stop only the Spring Boot process with `Ctrl+C`, then start it again using the same `MONGODB_URI`. Keep MongoDB and its named volume running. Confirm `GET /api/executions/{id}` still returns the record and the IDE can refresh/reopen it. Delete only this test record:

```powershell
Invoke-WebRequest -Method Delete "http://localhost:8080/api/executions/$recordId"
```

The response should be HTTP `204`; a subsequent GET for that ID should return `404`. `docker compose down` stops MongoDB while retaining its named volume. Do not use `docker compose down -v` when preserving records.

### Day 13 environment verification record

Checked on 2026-12-03 on Windows 11 with Java 25.0.1 and Docker Desktop 4.95.0. Docker context `desktop-linux` and its Linux engine responded to `docker version` and `docker info`; Docker Compose configuration validated. The `default` context targets `npipe:////./pipe/docker_engine` and is unavailable, while the active `desktop-linux` context was healthy. WSL reports version 2 with the `docker-desktop` distribution running; the separate Ubuntu distribution is stopped. This accounts for the prior named-pipe error if that context was selected; why the earlier session used it was not established. No Docker Desktop reset, WSL change, or machine-wide change was needed. A local ignored `.env` was created with a random password; no credential was committed or printed.

The configured `mongo:8.0` container reached `healthy`. `GET /api/database/status` returned HTTP 200 with `status: CONNECTED`, database `polyglotmesh`, and history persistence enabled. The worker image `polyglotmesh-js-worker:day5` was rebuilt from the current backend classes. Its configured non-root UID is 65534; the worker invocation retains network isolation, a read-only root, dropped capabilities, no-new-privileges, memory/CPU/PID limits, bounded tmpfs mounts, and a 20-second deadline.

A real `POST /api/executions` returned HTTP 200 and `SUCCESS` for `console.log("PolyglotMesh Day 13 integration verified"); console.log(25 + 17);`. Output was `PolyglotMesh Day 13 integration verified` and `42`. The returned ID was `7e3e7fc0-7d61-47df-b089-d6afa9b1baa7`; history list and detail returned HTTP 200 with the source, output, status, duration, and timestamp. Spring Boot was stopped and restarted while MongoDB stayed healthy; the same ID returned HTTP 200 with those fields preserved. The test record was then deleted through the API (HTTP 204), and its subsequent detail request returned HTTP 404.

Backend `mvn test` and `mvn verify` each passed all 23 tests. Frontend `npm test` passed 23 tests in 6 files; `npm run build` passed TypeScript checking and bundling, with the existing large-chunk advisory. The Vite development server returned HTTP 200 for `/`, and the backend CORS preflight from `http://localhost:5173` returned HTTP 200. Frontend behavior is covered by the test suite; an interactive browser session was not run, so visual clicks through refresh/reopen/delete and crystal rendering were not manually observed during this verification.

### Docker Engine troubleshooting

If `docker version` shows only Client and no Server, run `docker context ls` and `docker context show`. On this machine the `default` context targeted `npipe:////./pipe/docker_engine` and was unavailable, while `desktop-linux` targeted Docker Desktop's `dockerDesktopLinuxEngine` pipe and was healthy. Select `desktop-linux` with `docker context use desktop-linux` only when that is the intended installed Linux engine. Check `docker info`, `docker compose version`, Docker Desktop, and `wsl --status` before changing machine configuration. If the engine remains unavailable, stop at offline checks and report that MongoDB, worker execution, and restart survival have not been verified; do not reset Docker Desktop or remove WSL data as a troubleshooting shortcut.

## GraalVM 25.1 prototype and Python status

`backend/prototypes/graalvm-25.1/` tests JavaScript and controlled GraalPy evaluation with aligned 25.1.3 components. Its ADR records passing prototype tests on Oracle JDK 25.0.1 using a fallback runtime, and the limitations of that environment. This isolated experiment is feasibility evidence only: it does not establish production availability, optimizing runtime behavior, or an OS sandbox for Python.

Production currently uses the GraalJS 24.1.2 dependency line and a Docker-isolated JavaScript worker. Do not claim Python is available from the production API.

## Current limitations

- Only JavaScript is accepted by the production execution API.
- Docker is required for the default isolated provider, and the worker image must be built locally.
- Runtime capabilities report the API process runtime, not Docker readiness.
- The live MongoDB and Docker flow requires a running Docker daemon, configured `.env` credentials, and a locally built worker image.
- The runtime compatibility findings and Python prototype results are specific to the separately documented environment.

## Future development roadmap

- Revalidate the runtime compatibility prototype on matching supported JDK/GraalVM distributions and current component releases.
- Evaluate isolate-based runtime compilation on supported platforms.
- With a separately tagged worker, assess Python image size, startup and memory cost, request protocol, errors, timeout behavior, and OS isolation controls before proposing any production API change.
- Add an explicit Docker readiness capability only if a reliable backend contract and operational need are established.

These are proposed next steps, not implemented production features.
