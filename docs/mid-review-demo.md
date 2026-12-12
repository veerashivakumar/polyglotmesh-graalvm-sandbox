# PolyglotMesh mid-review demonstration

Historical note: the dated Day 13–15 verification records below describe earlier implementation states. The current implementation supports JavaScript, Python and Ruby Docker workers, same-JVM GraalPy interoperability for fixed approved workflows, and named MongoDB scripts. Java remains the host and arbitrary Java guest source is unsupported. Current runtime details and build steps are in [architecture.md](architecture.md) and [api.md](api.md).

## 5–8 minute reviewer walkthrough

### Before the review

Use three PowerShell terminals from the repository root. Confirm Docker Desktop is running and `docker context show` reports the intended context. Load Java 25 in the backend terminal with `Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass` followed by `. .\scripts\setup-polyglotmesh-env.ps1`. Confirm the local `.env` exists and has a non-placeholder MongoDB password; never print it or commit it. The setup script is session-local and does not modify machine-wide settings.

Start or confirm MongoDB with `docker compose up -d mongodb`, then wait for `docker compose ps` to report `healthy`. Confirm both worker images exist with `docker image inspect polyglotmesh-js-worker:day5 polyglotmesh-python-worker:day19`. If either is missing, follow the worker build steps in the runbook below. In the backend terminal, load the same MongoDB URI configured in `.env` without echoing credentials, then run `mvn.cmd spring-boot:run` from `backend/`. Wait for `http://localhost:8080/api/health` to return HTTP 200. In a third terminal, run `npm.cmd run dev` from `frontend/` and open the printed Vite URL, usually `http://localhost:5173`.

Check ports before starting anything. If 27017, 8080, or 5173 is already occupied, verify whether it is the expected MongoDB, backend, or Vite process before starting another copy. Do not stop unrelated processes. The repository deliberately uses separate terminal commands instead of a background launcher that could hide credentials or leave duplicate server processes.

### Walkthrough (about 6 minutes)

1. **Runtime Hub (1 minute):** show the live backend indicator, reported runtime capabilities, and Three.js crystal. Explain that `/api/health` and runtime capabilities are separate checks.
2. **Polyglot IDE (2 minutes):** select JavaScript and run:

   ```javascript
   console.log("PolyglotMesh Mid-Review Demo");
   console.log(25 + 17);
   ```

   Click **Run Code**. Show the real API response, including `SUCCESS`, output (`PolyglotMesh Mid-Review Demo` and `42`), duration, and execution ID. The browser request should be visible in Developer Tools under Network as `POST http://localhost:8080/api/executions` with HTTP 200. If it fails, show the UI error and report execution as unverified.

   Then select Python and run:

   ```python
   print("PolyglotMesh Mid-Review Demo")
   print(25 + 17)
   ```

   Confirm `SUCCESS`, the same two output lines, and the Python execution ID. Each language runs in its separate configured worker; if either request fails, report that execution as unverified.

3. **Execution History (1 minute):** refresh the IDE history, reopen each new execution to restore its source, and delete only those test records. Refresh and confirm they are gone. For the restart check, create separate records and retain their IDs before restarting the backend.
4. **Database Integration (30 seconds):** refresh status and show the live MongoDB ping result. A connected label is only valid when the API reports `CONNECTED`.
5. **Sandbox Isolation (1 minute):** describe the actual one-shot Docker worker controls listed in the window and architecture guide. Point out that `in-process` development mode has no OS process boundary.
6. **Zero-Copy Audit (30 seconds):** show `NOT MEASURED`. No zero-copy performance measurements are available; do not present estimates or worker execution timings as measurements.
7. **Persistence (1 minute):** stop only Spring Boot with Ctrl+C, leave MongoDB and its volume running, restart Spring Boot with the same URI, and retrieve the retained JavaScript and Python execution IDs from history. Do this with executions that have not been deleted.

For a plain-language implementation explanation, see [mid-review-technical-guide.md](mid-review-technical-guide.md).

## Project overview

PolyglotMesh is a Java-hosted polyglot runtime sandbox. The Spring Boot WebFlux service accepts JavaScript or Python execution requests and, by default, starts a one-shot Docker worker for the selected language. Java is the host language, not an executable guest language; Ruby is unsupported. The React and Vite frontend recreates the five-window studio reference and uses the service health, runtime capability, and execution APIs.

## Problem statement

Embedding guest languages in a Java application is useful for controlled scripting, but it needs a clear boundary between host and guest and a way to report output and failures. This demonstration shows both supported guest paths, JavaScript and Python, and their current container controls. Java is used to implement the Spring Boot host; Java guest execution and Ruby execution are unsupported.

## Architecture

```mermaid
flowchart LR
  UI[React Studio] -->|GET health and capabilities| API[Spring Boot API]
  UI -->|POST JavaScript or Python source| API
  API -->|one request over stdin| JS[One-shot GraalJS worker]
  API -->|one request over stdin| PY[One-shot GraalPy worker]
  JS -->|evaluation result| API
  PY -->|evaluation result| API
  API -->|actual output, status, duration| UI
```

The UI's runtime capability response describes the runtime detected inside the API process. Docker worker availability is checked when an execution is attempted; the capability endpoint does not report Docker Engine status.

## Technologies used

- Java 25 and Spring Boot WebFlux
- GraalVM Polyglot API with GraalJS Community 24.1.2 in production
- Docker workers based on Eclipse Temurin 25 JRE (JavaScript) and GraalPy Community (Python)
- React, TypeScript, and Vite
- Maven and Vitest

## Current implementation

- `GET /api/health` reports backend health.
- `GET /api/runtime/capabilities` reports runtime and language detection from the API process.
- `POST /api/executions` accepts JavaScript or Python and returns an execution ID, `SUCCESS` or `ERROR`, output, error, and execution duration.
- JavaScript runs in a GraalJS worker; Python runs in a separate GraalPy worker. Docker is the default execution provider. Each request uses a new container with networking disabled, a read-only root, dropped capabilities, no-new-privileges, memory/CPU/PID limits, and a non-root user.
- Studio examples are loaded into the editor without running. Execution history is loaded from MongoDB and can be refreshed, reopened, and deleted.
- The IDE supports JavaScript and Python execution. Java is the Spring Boot host language and cannot be selected as a guest execution language; Ruby is unsupported.
- Zero-Copy Audit has no measured benchmark data. The audit window displays that limitation instead of generated sample results.

## Prerequisites

- Java 25 JDK and Maven 3.9 or newer
- Node.js and npm
- Docker Desktop or Docker Engine running
- The worker images `polyglotmesh-js-worker:day5` and `polyglotmesh-python-worker:day19`

## Start the backend

Follow the [end-to-end runbook](#end-to-end-docker-mongodb-and-history-runbook) to start MongoDB, configure `MONGODB_URI`, build both worker images, and start the backend. The environment setup script must be dot-sourced in each PowerShell terminal before Maven commands. Default API address is `http://localhost:8080`.

## Start the frontend

In another PowerShell session:

```powershell
Set-Location C:\Users\veera\Documents\PolyglotMesh\frontend
npm ci
npm run dev
```

Open the Vite URL, usually `http://localhost:5173`. To use another backend, set `VITE_API_BASE_URL` before starting Vite, for example `$env:VITE_API_BASE_URL = 'http://localhost:8080'`.

## Browser demonstration sequence

1. Start MongoDB using the [end-to-end runbook](#end-to-end-docker-mongodb-and-history-runbook) and wait for its health check.
2. Build or confirm both worker images (`polyglotmesh-js-worker:day5` and `polyglotmesh-python-worker:day19`), then start the backend with the same `MONGODB_URI` configured for MongoDB.
3. Start the frontend from `frontend/` with `npm.cmd run dev` and open the Vite URL, usually `http://localhost:5173`.
4. Open **Runtime Hub**. Point out the backend indicator and crystal. Runtime name, Java version, and language capabilities are live only when the capability request succeeds.
5. Navigate to **Polyglot IDE**, select JavaScript, and enter:

   ```javascript
   console.log("PolyglotMesh Day 14 browser test");
   console.log(100 + 25);
   ```

6. Click **Run Code**. The browser sends the source to `POST /api/executions`; the backend uses the JavaScript Docker worker. Show the returned output, status, and API-reported duration. A frontend build or a previous API test is not evidence of this live browser execution.
7. Select Python and run:

   ```python
   print("PolyglotMesh Day 19 browser test")
   print(100 + 25)
   ```

   Confirm output `PolyglotMesh Day 19 browser test` and `125`, then show the returned status, duration, and execution ID. If this live request fails, report Python execution as unverified.
8. In **Execution History**, click **Refresh** and confirm both records appear. Click **Reopen** on each and confirm the editor receives the saved source.
9. Delete only the two new browser-demo records. Refresh history and confirm they are gone.
10. Open **Database Integration**, click **Refresh status**, and show the current `/api/database/status` result.
11. Briefly explain the configured Docker restrictions on **Sandbox Isolation**. Distinguish the Docker process boundary from the development-only in-process JavaScript context. Java remains the host language; Java and Ruby guest execution are unsupported.
12. Explain on **Zero-Copy Audit** that no zero-copy performance measurements are available; do not present illustrative values or execution timings as benchmarks.
13. If a live dependency is unavailable, show the UI's unavailable state and report the affected demo steps as unverified. Do not describe earlier API or automated checks as browser verification.

Other selectable examples demonstrate console output, array processing, JSON transformation, and guest errors. Selecting an example loads source without executing it.

## Day 14 browser QA record

On 2026-12-04, Chrome was used against the Vite frontend at desktop 1440 × 900, laptop 1366 × 768, tablet 768 × 1024, and mobile 390 × 844. All five navigation buttons opened their matching content with the correct active state. No horizontal document overflow or blank window was observed at those sizes. The browser loaded the Three.js canvas and obtained a WebGL2 context. Quick dispatch moved typed JavaScript into the IDE editor, and the Run button sent a request to `http://localhost:8080/api/executions`.

The backend and Docker daemon were unavailable during this browser session. The execution request therefore returned the expected connection-failure state with no fabricated output; history refresh retried its API request and showed a fetch error, while Database Integration refresh retried its status request and remained disconnected. Runtime capabilities showed an API error; language badges now settle to “Not reported” after a failed capability request. These unavailable states were observed in Chrome, but successful backend execution, persisted-history refresh/reopen/delete, connected database display, and Docker worker behavior were not verified in this session. The crystal rendered with WebGL2; pointer drag input was exercised with reduced motion enabled, and its canvas disappeared when navigating away. Visual spin boost, pulse appearance, animation smoothness, and GPU resource disposal were not measured manually. Day 13 records separate backend/API and Docker/MongoDB verification, not browser interaction.

The browser console showed failed localhost API requests caused by the unavailable backend. It showed no JavaScript exceptions or React warnings in the observed interactions. The missing favicon request seen on the first pass was fixed with an inline project mark; the follow-up pass had no favicon 404. The original standalone HTML reference file was not present in this checkout, so visual comparison against that source was not possible.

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

Wait until `mongodb` reports `healthy`. Then prepare and build both worker images from the repository root:

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
. .\scripts\setup-polyglotmesh-env.ps1
mvn.cmd -f backend\pom.xml package
Push-Location backend
mvn.cmd dependency:copy-dependencies -DoutputDirectory=target/dependency
Pop-Location
docker build -f backend/Dockerfile.worker -t polyglotmesh-js-worker:day5 .
docker build -f backend/Dockerfile.python-worker -t polyglotmesh-python-worker:day19 .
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
$jsBody = @{ language = 'javascript'; code = 'console.log("day19-js-" + (6 * 7));' } | ConvertTo-Json
$jsCreated = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/executions -ContentType 'application/json' -Body $jsBody
$jsId = $jsCreated.executionId
$pythonBody = @{ language = 'python'; code = 'print("day19-python-" + str(6 * 7))' } | ConvertTo-Json
$pythonCreated = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/executions -ContentType 'application/json' -Body $pythonBody
$pythonId = $pythonCreated.executionId
Invoke-RestMethod "http://localhost:8080/api/executions/$jsId"
Invoke-RestMethod "http://localhost:8080/api/executions/$pythonId"
Invoke-RestMethod 'http://localhost:8080/api/executions?page=0&size=20'
```

Confirm both execution responses have status `SUCCESS`, the expected `day19-js-42` and `day19-python-42` output, and distinct execution IDs. The history records should contain source, output, status, duration, and timestamp. Java and Ruby guest requests should be rejected with HTTP 400. In the IDE, refresh history and reopen both records.

Stop only the Spring Boot process with `Ctrl+C`, then start it again using the same `MONGODB_URI`. Keep MongoDB and its named volume running. Confirm `GET /api/executions/{id}` still returns the record and the IDE can refresh/reopen it. Delete only this test record:

```powershell
Invoke-WebRequest -Method Delete "http://localhost:8080/api/executions/$jsId"
Invoke-WebRequest -Method Delete "http://localhost:8080/api/executions/$pythonId"
```

Both delete responses should be HTTP `204`; subsequent GET requests for those IDs should return `404`. `docker compose down` stops MongoDB while retaining its named volume. Do not use `docker compose down -v` when preserving records.

### Day 13 environment verification record

Checked on 2026-12-03 on Windows 11 with Java 25.0.1 and Docker Desktop 4.95.0. Docker context `desktop-linux` and its Linux engine responded to `docker version` and `docker info`; Docker Compose configuration validated. The `default` context targets `npipe:////./pipe/docker_engine` and is unavailable, while the active `desktop-linux` context was healthy. WSL reports version 2 with the `docker-desktop` distribution running; the separate Ubuntu distribution is stopped. This accounts for the prior named-pipe error if that context was selected; why the earlier session used it was not established. No Docker Desktop reset, WSL change, or machine-wide change was needed. A local ignored `.env` was created with a random password; no credential was committed or printed.

The configured `mongo:8.0` container reached `healthy`. `GET /api/database/status` returned HTTP 200 with `status: CONNECTED`, database `polyglotmesh`, and history persistence enabled. The worker image `polyglotmesh-js-worker:day5` was rebuilt from the current backend classes. Its configured non-root UID is 65534; the worker invocation retains network isolation, a read-only root, dropped capabilities, no-new-privileges, memory/CPU/PID limits, bounded tmpfs mounts, and a 20-second deadline.

A real `POST /api/executions` returned HTTP 200 and `SUCCESS` for `console.log("PolyglotMesh Day 13 integration verified"); console.log(25 + 17);`. Output was `PolyglotMesh Day 13 integration verified` and `42`. The returned ID was `7e3e7fc0-7d61-47df-b089-d6afa9b1baa7`; history list and detail returned HTTP 200 with the source, output, status, duration, and timestamp. Spring Boot was stopped and restarted while MongoDB stayed healthy; the same ID returned HTTP 200 with those fields preserved. The test record was then deleted through the API (HTTP 204), and its subsequent detail request returned HTTP 404.

Backend `mvn test` and `mvn verify` each passed all 23 tests. Frontend `npm test` passed 23 tests in 6 files; `npm run build` passed TypeScript checking and bundling, with the existing large-chunk advisory. The Vite development server returned HTTP 200 for `/`, and the backend CORS preflight from `http://localhost:5173` returned HTTP 200. Frontend behavior is covered by the test suite; an interactive browser session was not run, so visual clicks through refresh/reopen/delete and crystal rendering were not manually observed during this verification.

### Docker Engine troubleshooting

If `docker version` shows only Client and no Server, run `docker context ls` and `docker context show`. On this machine the `default` context targeted `npipe:////./pipe/docker_engine` and was unavailable, while `desktop-linux` targeted Docker Desktop's `dockerDesktopLinuxEngine` pipe and was healthy. Select `desktop-linux` with `docker context use desktop-linux` only when that is the intended installed Linux engine. Check `docker info`, `docker compose version`, Docker Desktop, and `wsl --status` before changing machine configuration. If the engine remains unavailable, stop at offline checks and report that MongoDB, worker execution, and restart survival have not been verified; do not reset Docker Desktop or remove WSL data as a troubleshooting shortcut.

## GraalVM 25.1 prototype and Python worker

`backend/prototypes/graalvm-25.1/` tests JavaScript and controlled GraalPy evaluation with aligned 25.1.3 components. Its ADR records passing prototype tests on Oracle JDK 25.0.1 using a fallback runtime, and the limitations of that environment. This isolated experiment is feasibility evidence only: it does not establish production availability, optimizing runtime behavior, or an OS sandbox for Python.

The current execution API supports Python through the separate GraalPy worker described above. This is distinct from the prototype and its validation evidence. Java guest execution and Ruby remain unsupported.

## Current limitations

- JavaScript and Python are accepted by the production execution API; Java guest execution and Ruby are unsupported.
- Docker is required for the default isolated provider, and both worker images must be available locally.
- Runtime capabilities report the API process runtime, not Docker readiness.
- The live MongoDB and Docker flow requires a running Docker daemon, configured `.env` credentials, and a locally built worker image.
- The runtime compatibility findings and Python prototype results are specific to the separately documented environment.

## Day 15 verification record (2026-12-06)

On the current Windows 11 workspace, Docker context `desktop-linux` and Docker Engine 29.8.2 were available. The existing MongoDB Compose service reported `healthy`, and the `polyglotmesh-js-worker:day5` image was present. Java 25.0.1 and Maven 3.10.0 were used after loading the repository's environment script with a process-scoped PowerShell execution-policy bypass. The local URI was read from the ignored `.env` without printing its credentials.

The backend started on port 8080. Health returned HTTP 200; runtime capabilities reported `INITIALIZED`, JavaScript `AVAILABLE`, and host Java 25.0.1; database status reported `CONNECTED`. A real Docker-worker execution of the Day 15 source returned HTTP 200 and `SUCCESS`, outputting `PolyglotMesh Mid-Review Demo` and `42`. Its MongoDB history detail included the submitted source and output. The backend was then stopped and restarted while MongoDB remained running; the same execution ID returned the same source and output. That test record was deleted through the API (HTTP 204), and its subsequent detail request returned HTTP 404.

The Vite server returned HTTP 200 at `http://localhost:5173/`. A CORS preflight from `http://localhost:5173` to the execution API returned HTTP 200. Backend `mvn test` and `mvn verify` passed 23 tests; frontend `npm test` passed 24 tests in 6 files, and `npm run build` passed TypeScript checking and bundling. Vite emitted the existing advisory that the Three.js chunk exceeds 500 kB after minification.

No browser automation tool is available in this environment. The HTTP, CORS, runtime, execution, history, and restart checks above are live integration checks, not a claim that Chrome navigation, crystal rendering, or browser-driven history controls were manually exercised in this run. Use the walkthrough above in Chrome to complete those visual steps.

## Future development roadmap

- Revalidate the runtime compatibility prototype on matching supported JDK/GraalVM distributions and current component releases.
- Evaluate isolate-based runtime compilation on supported platforms.
- Continue assessing Python worker startup, resource cost, request protocol, errors, timeout behavior, and OS isolation controls.
- Add an explicit Docker readiness capability only if a reliable backend contract and operational need are established.

These are proposed next steps, not implemented production features.
