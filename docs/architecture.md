# Architecture and implementation status

## Components

The backend is a Java 25 Spring Boot 3 WebFlux application. `HealthController` exposes HTTP application health. `PolyglotRuntimeService` owns one GraalVM Polyglot `Engine`, initializes candidate guest languages in short-lived restricted `Context`s, and closes the engine during Spring shutdown. `RuntimeCapabilitiesService` verifies each installed worker by executing a small guest program and checking its output; a language is not reported as `AVAILABLE` when its worker cannot execute. `ExecutionController` sends blocking execution work to Reactor's bounded elastic scheduler. `ExecutionService` validates the request and delegates to `ExecutionProvider`. Health is separate from runtime capability: `/api/health` reports whether the HTTP app can answer, while `/api/runtime/capabilities` also verifies usable guest workers.

## Execution process boundary

Docker is the default provider (`EXECUTION_PROVIDER=docker`). Each request starts a short-lived worker container via a fixed `ProcessBuilder` argument list: `polyglotmesh-js-worker:day5` runs JavaScript and `polyglotmesh-python-worker:day19` runs Python. The bounded JSON protocol is sent on stdin and returns one structured JSON result on stdout. The backend enforces a 20-second wall-clock deadline, kills timed-out containers, and uses Docker `--rm` cleanup plus forced removal on timeout. Worker/daemon failures become HTTP 503 or 502; there is no in-process fallback. `EXECUTION_PROVIDER=in-process` explicitly enables the context-based JavaScript implementation for local development only.

The JavaScript image recipe is `backend/Dockerfile.worker`. The GraalPy image recipe is `backend/Dockerfile.python-worker`; it pins the official GraalPy Community standalone image by digest and adds only the protocol adapter. From the repository root, prepare the JavaScript worker classpath and build both images:

```powershell
Set-Location backend
mvn.cmd clean package dependency:copy-dependencies
Set-Location ..
docker build -f backend/Dockerfile.worker -t polyglotmesh-js-worker:day5 .
docker build -f backend/Dockerfile.python-worker -t polyglotmesh-python-worker:day19 .
```

`WORKER_IMAGE` and `PYTHON_WORKER_IMAGE` select the respective images; the local tags are mutable, while the GraalPy base layer is digest-pinned. Each container applies `--network=none`, `--read-only`, all capabilities dropped, `no-new-privileges`, 128 MiB memory, 0.5 CPU, 32 processes, UID/GID 65534, a 16 MiB noexec/nosuid tmpfs at `/tmp`, and no host mounts or Docker socket. Docker's default seccomp policy is left in effect rather than explicitly overridden. JavaScript also gets a separate 32 MiB executable tmpfs at `/graal-cache` for GraalVM runtime resources. Python runs in the standalone GraalPy runtime and does not receive that cache mount. Both tmpfs mounts disappear with their one-shot container. No application secrets are forwarded. JavaScript additionally denies Polyglot host access, IO, environment, native access, process creation, guest threads, and polyglot access; Python relies on its separate OS-isolated container, no host mounts, read-only root, and disabled network. The backend caps source at 20,000 characters, output at 16 KiB, JSON response at 128,000 bytes, and worker execution at 20 seconds. On timeout or interruption the backend kills its Docker CLI process and requests forced container removal; it logs if cleanup cannot be confirmed.

Earlier Day 5 worker and backend-to-worker verification used Docker Desktop 29.8.2 with its WSL2 engine. The current Day 19 worker images are separately built and covered by real integration checks when available; another daemon/runtime still needs its own verification. These prototypes do not provide seccomp/AppArmor customization, request authentication, rate limiting, or durable job management. The GraalVM Context is a language-level restriction; only the separate container provides an OS process boundary.

The Polyglot API is the Java API used to discover engines and create guest-language contexts. An `Engine` shares runtime infrastructure and language installations; a `Context` is the isolated environment in which a language is initialized or code can execute. JavaScript execution contexts are not shared between requests. The JavaScript worker disables host access, host class lookup, filesystem and socket IO, environment access, native access, process creation, guest threads, and polyglot access; output and error streams are captured in a bounded buffer. Python does not run in this Polyglot Engine: its separate GraalPy standalone process relies on Docker's OS-level boundaries. These language controls are defense in depth, not a production security boundary without container isolation.

The frontend is a React and TypeScript five-window studio matching the supplied light reference: Runtime Hub, Polyglot IDE, Sandbox Isolation, Zero-Copy Audit, and Database Integration. The IDE submits JavaScript or Python to the execution API, then refreshes a paged MongoDB-backed execution history that can reopen source and delete individual records. Submitted source code, output, errors, and execution metadata are stored; users should not submit secrets. If the persistence write fails, the API returns HTTP 503 and does not report the execution as successfully saved. The Database Integration view renders `/api/database/status`, which performs a live MongoDB ping. Ruby and Java source-code guest execution remain unavailable; audit measurements remain unavailable.

## MongoDB and execution records

Spring Data MongoDB requires `MONGODB_URI`; there is no unauthenticated URI fallback. Mongo client timeouts are 3 seconds for server selection/connect and 5 seconds for socket reads. The `executions` collection stores execution ID, language, success/error status, UTC completion time, duration, bounded output, guest error, and submitted source (already capped at 20,000 characters). No user credentials or environment variables are copied into a record. Guest execution errors returned by the worker are saved as records too. History GET and DELETE endpoints execute blocking Mongo calls on Reactor's bounded elastic scheduler. The Compose port is published on `127.0.0.1` only by default.

For local development, copy `.env.example` to `.env`, replace its sample password, then run `docker compose up -d mongodb`. A host-run backend must use a host-reachable `MONGODB_URI` with those credentials. `docker compose down` stops the service while retaining the named data volume; `docker compose down -v` deletes stored history. Configure `MONGODB_IMAGE`, `MONGO_PORT`, `MONGO_ROOT_USERNAME`, and `MONGO_ROOT_PASSWORD` through `.env`. Mongo status reports disconnected when a live ping fails. Execution requests cannot claim persistence success during an outage.

The end-to-end runbook is in [mid-review-demo.md](mid-review-demo.md#end-to-end-docker-mongodb-and-history-runbook). Day 19 verification on 2026-12-10 passed all 47 backend Maven tests, including four real Python Docker integration tests and 10/10 JavaScript worker benchmark executions. The frontend passed 25 tests and its TypeScript-checked production build. Live API checks against MongoDB confirmed JavaScript and Python capability probes, execution output, record retrieval, and unsupported Java/Ruby rejection; temporary verification records were deleted afterward. These checks do not replace verification on another Docker daemon or production host.

## GraalVM and languages

The backend host uses JDK 25 and keeps Polyglot API/GraalJS at 24.1.2. Python is not embedded in that JVM: its worker uses the official GraalPy Community standalone 25.0.2 image (Python 3.12.8), pinned by digest. This separate native runtime avoids the startup and memory costs observed when GraalPy 25.1.3 was embedded in the current HotSpot worker. The runtime capability endpoint verifies each worker by executing a small program and checking its output.

JavaScript and Python are executable languages in separate isolated workers. Ruby is reported as not installed because no Ruby runtime is packaged. Java is the host implementation language; the project does not compile or run arbitrary Java source as guest code. If the whole Polyglot engine fails to initialize, candidate languages are `NOT_CHECKED`; if an installed worker fails its execution probe, it is `INITIALIZATION_FAILED`. Python is not supported by the development-only in-process provider.

## Configuration

| Variable | Application | Default | Purpose |
| --- | --- | --- | --- |
| `SERVER_PORT` | Backend | `8080` | HTTP listen port |
| `SERVER_ADDRESS` | Backend | `127.0.0.1` | HTTP bind address. Set explicitly when a container/proxy deployment needs another interface. |
| `FRONTEND_ORIGIN` | Backend | `http://localhost:5173` | Single allowed browser origin for `/api/**` `GET`, `POST`, `DELETE`, and preflight `OPTIONS`. Allowed request headers are `Accept` and `Content-Type`. |
| `MONGODB_URI` | Backend | Required | MongoDB connection URI. Configure credentials through the environment; no unauthenticated fallback is provided. |
| `WORKER_IMAGE` | Backend | `polyglotmesh-js-worker:day5` | JavaScript Docker worker image reference. Prefer a verified immutable digest outside local development. |
| `PYTHON_WORKER_IMAGE` | Backend | `polyglotmesh-python-worker:day19` | Python Docker worker image reference. Its GraalPy base is pinned by digest. |
| `VITE_API_BASE_URL` | Frontend | `http://localhost:8080` | Backend origin used by the API client |

The frontend reads Vite variables at build time. Never place secrets in `VITE_*` variables because they are included in browser assets. The API has no authentication or authorization; localhost binding and CORS are not substitutes for authentication. Use only in a controlled local environment until production access controls exist. See [security.md](security.md).

## Development and checks

Run `mvn spring-boot:run` in `backend/`, then `npm ci` and `npm run dev` in `frontend/`. Run `mvn verify` for backend checks and `npm test` and `npm run build` for frontend checks. Build both Docker workers as described above before using the default Docker execution provider. Maven tests use `target/graal-cache` for GraalVM internal resources. At runtime, the JavaScript worker uses a bounded Graal resource-cache tmpfs; Python runs from its standalone image.

## Limitations

Execution enforces a 20,000 character source limit, a 64 KiB request-body codec limit, a 16 KiB captured output limit, a one-million statement limit for JavaScript, and (in Docker mode) a 20-second bounded container deadline for either language. In-process development mode has a best-effort two-second JavaScript context cancellation and does not supply a process boundary or hard memory quota. JavaScript context creation and cleanup are included in its reported duration. Docker memory/CPU/PID limits and wall-clock timeout provide the process boundary for both languages.
