# Architecture and implementation status

## Components

The backend is a Java 25 Spring Boot 3 WebFlux application. `HealthController` exposes HTTP application health. `PolyglotRuntimeService` owns one GraalVM Polyglot `Engine`, initializes candidate guest languages in short-lived restricted `Context`s, and closes the engine during Spring shutdown. `RuntimeCapabilitiesService` verifies each installed worker by executing a small guest program and checking its output; a language is not reported as `AVAILABLE` when its worker cannot execute. `ExecutionController` sends blocking execution work to Reactor's bounded elastic scheduler. `ExecutionService` validates the request and delegates to `ExecutionProvider`. Health is separate from runtime capability: `/api/health` reports whether the HTTP app can answer, while `/api/runtime/capabilities` also verifies usable guest workers.

## Execution process boundary

Docker is the default provider (`EXECUTION_PROVIDER=docker`). Each request starts a short-lived worker container via a fixed `ProcessBuilder` argument list: `polyglotmesh-js-worker:day5` runs JavaScript, `polyglotmesh-python-worker:day19` runs Python, and `polyglotmesh-ruby-worker:day20` runs Ruby. The bounded JSON protocol is sent on stdin and returns one structured JSON result on stdout. The backend enforces a 20-second wall-clock deadline, kills timed-out containers, and uses Docker `--rm` cleanup plus forced removal on timeout. Worker/daemon failures become HTTP 503 or 502; there is no in-process fallback. `EXECUTION_PROVIDER=in-process` explicitly enables the context-based JavaScript implementation for local development only.

The JavaScript image recipe is `backend/Dockerfile.worker`. The GraalPy image recipe is `backend/Dockerfile.python-worker`; it pins the official GraalPy Community standalone image by digest and adds only the protocol adapter. The Ruby image recipe is `backend/Dockerfile.ruby-worker`; it pins Ruby 3.3.7-slim by digest and runs only the Ruby protocol adapter. From the repository root, prepare the JavaScript worker classpath and build all three images:

```powershell
Set-Location backend
mvn.cmd clean package dependency:copy-dependencies
Set-Location ..
docker build -f backend/Dockerfile.worker -t polyglotmesh-js-worker:day5 .
docker build -f backend/Dockerfile.python-worker -t polyglotmesh-python-worker:day19 .
docker build -f backend/Dockerfile.ruby-worker -t polyglotmesh-ruby-worker:day20 .
```

`WORKER_IMAGE`, `PYTHON_WORKER_IMAGE`, and `RUBY_WORKER_IMAGE` select the respective images; the local tags are mutable, while the GraalPy and Ruby base layers are digest-pinned. Each container applies `--network=none`, `--read-only`, all capabilities dropped, `no-new-privileges`, 128 MiB memory, 0.5 CPU, 32 processes, UID/GID 65534, a 16 MiB noexec/nosuid tmpfs at `/tmp`, and no host mounts or Docker socket. Docker's default seccomp policy is left in effect rather than explicitly overridden. JavaScript also gets a separate 32 MiB executable tmpfs at `/graal-cache` for GraalVM runtime resources. Python runs in the standalone GraalPy runtime and Ruby in the pinned Ruby runtime; neither receives that cache mount. Temporary filesystems disappear with their one-shot container. No application secrets are forwarded. JavaScript additionally denies Polyglot host access, IO, environment, native access, process creation, guest threads, and polyglot access; Python and Ruby rely on their separate OS-isolated containers, no host mounts, read-only roots, and disabled networks. The backend caps source at 20,000 characters, output and Ruby standard error at 16 KiB each, JSON response at 128,000 bytes, and worker execution at 20 seconds. On timeout or interruption the backend kills its Docker CLI process and requests forced container removal; it logs if cleanup cannot be confirmed.

Earlier Day 5 worker and backend-to-worker verification used Docker Desktop 29.8.2 with its WSL2 engine. The current Day 19 worker images are separately built and covered by real integration checks when available; another daemon/runtime still needs its own verification. These prototypes do not provide seccomp/AppArmor customization, request authentication, rate limiting, or durable job management. The GraalVM Context is a language-level restriction; only the separate container provides an OS process boundary.

The Polyglot API is the Java API used to discover engines and create guest-language contexts. An `Engine` shares runtime infrastructure and language installations; a `Context` is the isolated environment in which a language is initialized or code can execute. JavaScript execution contexts are not shared between requests. The JavaScript worker disables host access, host class lookup, filesystem and socket IO, environment access, native access, process creation, guest threads, and polyglot access; output and error streams are captured in a bounded buffer. Python and Ruby run outside this Polyglot Engine in separate standalone workers; the Ruby worker captures bounded stdout and stderr separately. Both rely on Docker's OS-level boundaries. These language controls are defense in depth, not a production security boundary without container isolation.

The frontend is a React and TypeScript five-window studio matching the supplied light reference: Runtime Hub, Polyglot IDE, Sandbox Isolation, Zero-Copy Audit, and Database Integration. The IDE submits JavaScript, Python, or Ruby to the execution API, then refreshes a paged MongoDB-backed execution history that can reopen source and delete individual records. Submitted source code, output, stderr, guest errors, and execution metadata are stored; users should not submit secrets. If the persistence write fails, the API returns HTTP 503 and does not report the execution as successfully saved. The Database Integration view renders `/api/database/status`, which performs a live MongoDB ping. Java source-code guest execution remains unavailable; audit measurements remain unavailable.

## MongoDB and execution records

Spring Data MongoDB defaults to `mongodb://localhost:27017/polyglotmesh`; set `MONGODB_URI` for authenticated or remote MongoDB. This lets the API start when MongoDB is down so history can return an explicit HTTP 503 instead of preventing health and capability checks. Mongo client timeouts are 3 seconds for server selection/connect and 5 seconds for socket reads. The `executions` collection stores execution ID, language, success/error status, UTC completion time, duration, bounded output, optional stderr, guest error, and submitted source (already capped at 20,000 characters). No user credentials or environment variables are copied into a record. Guest execution errors returned by the worker are saved as records too. History GET and DELETE endpoints execute blocking Mongo calls on Reactor's bounded elastic scheduler. The Compose port is published on `127.0.0.1` only by default.

For local development, copy `.env.example` to `.env`, replace its sample password, then run `docker compose up -d mongodb`. A host-run backend must use a host-reachable `MONGODB_URI` with those credentials. `docker compose down` stops the service while retaining the named data volume; `docker compose down -v` deletes stored history. Configure `MONGODB_IMAGE`, `MONGO_PORT`, `MONGO_ROOT_USERNAME`, and `MONGO_ROOT_PASSWORD` through `.env`. Mongo status reports disconnected when a live ping fails. Execution requests cannot claim persistence success during an outage.

The end-to-end runbook is in [mid-review-demo.md](mid-review-demo.md#end-to-end-docker-mongodb-and-history-runbook). Day 19 verification on 2026-12-10 is a historical record of 47 backend tests, Python integration checks, JavaScript worker benchmark executions, and live API checks from that date. Current Ruby and MongoDB verification results should be taken from the latest test run, not that historical record. These checks do not replace verification on another Docker daemon or production host.

## GraalVM and languages

The backend host uses JDK 25 with Polyglot API, GraalJS and GraalPy at 25.1.3. GraalJS and GraalPy can run in explicit in-process contexts, while Docker remains the default provider for untrusted code. The runtime capability endpoint reports the active provider and verifies each Docker worker.

JavaScript and Python can execute in the same Java process under explicit in-process mode. Ruby has a pinned Docker worker and is not available as a same-JVM Truffle language. JavaScript, Python, and Ruby are executable through Docker; Java is the host implementation language and arbitrary Java guest source is not implemented.

## Configuration

| Variable | Application | Default | Purpose |
| --- | --- | --- | --- |
| `SERVER_PORT` | Backend | `8080` | HTTP listen port |
| `SERVER_ADDRESS` | Backend | `127.0.0.1` | HTTP bind address. Set explicitly when a container/proxy deployment needs another interface. |
| `FRONTEND_ORIGIN` | Backend | `http://localhost:5173` | Single allowed browser origin for `/api/**` `GET`, `POST`, `DELETE`, and preflight `OPTIONS`. Allowed request headers are `Accept` and `Content-Type`. |
| `MONGODB_URI` | Backend | `mongodb://localhost:27017/polyglotmesh` | MongoDB connection URI. Set it for authenticated databases such as the Compose service. |
| `WORKER_IMAGE` | Backend | `polyglotmesh-js-worker:day5` | JavaScript Docker worker image reference. Prefer a verified immutable digest outside local development. |
| `PYTHON_WORKER_IMAGE` | Backend | `polyglotmesh-python-worker:day19` | Python Docker worker image reference. Its GraalPy base is pinned by digest. |
| `RUBY_WORKER_IMAGE` | Backend | `polyglotmesh-ruby-worker:day20` | Ruby Docker worker image reference. Its Ruby base is pinned by digest. |
| `VITE_API_BASE_URL` | Frontend | `http://localhost:8080` | Backend origin used by the API client |

The frontend reads Vite variables at build time. Never place secrets in `VITE_*` variables because they are included in browser assets. The API has no authentication or authorization; localhost binding and CORS are not substitutes for authentication. Use only in a controlled local environment until production access controls exist. See [security.md](security.md).

## Development and checks

Run `mvn spring-boot:run` in `backend/`, then `npm ci` and `npm run dev` in `frontend/`. Run `mvn verify` for backend checks and `npm test` and `npm run build` for frontend checks. Build all three Docker workers as described above before using the default Docker execution provider. Maven tests use `target/graal-cache` for GraalVM internal resources. At runtime, the JavaScript worker uses a bounded Graal resource-cache tmpfs; Python and Ruby run from their standalone images.

## Limitations

Execution enforces a 20,000 character source limit, a 64 KiB request-body codec limit, a 16 KiB captured output limit per stream, a one-million statement limit for JavaScript, and (in Docker mode) a 20-second bounded container deadline for each language. In-process development mode has a best-effort two-second JavaScript context cancellation and does not supply a process boundary or hard memory quota. JavaScript context creation and cleanup are included in its reported duration. Docker memory/CPU/PID limits and wall-clock timeout provide the process boundary for all guest languages.
