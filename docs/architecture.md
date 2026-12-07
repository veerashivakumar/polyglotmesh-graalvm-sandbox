# Architecture and implementation status

## Components

The backend is a Java 25 Spring Boot 3 WebFlux application. `HealthController` exposes HTTP application health. `PolyglotRuntimeService` owns one GraalVM Polyglot `Engine`, initializes candidate guest languages in short lived restricted `Context`s, and closes the engine during Spring shutdown. `RuntimeCapabilitiesController` exposes the detected runtime state. `ExecutionController` sends blocking execution work to Reactor's bounded elastic scheduler. `ExecutionService` validates the request and delegates to `ExecutionProvider`. Health is separate from runtime capability: `/api/health` reports whether the HTTP app can answer, while `/api/runtime/capabilities` reports whether the polyglot engine and guest languages initialized.

## Execution process boundary

Docker is the default provider (`EXECUTION_PROVIDER=docker`). Each request starts one short-lived `polyglotmesh-js-worker:day5` container via a fixed `ProcessBuilder` argument list. The only guest input is a bounded JSON object on stdin; the worker emits one structured JSON result on stdout. The backend enforces a 20-second wall-clock deadline, kills timed-out containers, and uses Docker `--rm` cleanup plus forced removal on timeout. Worker/daemon failures become HTTP 503 or 502; there is no in-process fallback. `EXECUTION_PROVIDER=in-process` explicitly enables the former context-based implementation for local development only.

The worker image recipe is `backend/Dockerfile.worker`. From the repository root, prepare its classpath and build it with `cd backend; mvn dependency:copy-dependencies; cd ..; docker build -f backend/Dockerfile.worker -t polyglotmesh-js-worker:day5 .`. `WORKER_IMAGE` selects the image passed to Docker and can be set to an immutable digest, but the default local tag is mutable and the Dockerfile's `eclipse-temurin:25-jre` base is also tag-based. The container command applies `--network=none`, `--read-only`, all capabilities dropped, `no-new-privileges`, 128 MiB memory, 0.5 CPU, 32 processes, UID/GID 65534, a 16 MiB noexec/nosuid tmpfs at `/tmp`, and no host mounts or Docker socket. Docker's default seccomp policy is left in effect rather than explicitly overridden. A separate 32 MiB executable tmpfs at `/graal-cache`, owned by UID/GID 65534, stores GraalVM runtime resources; the image entry point explicitly sets `polyglot.engine.userResourceCache` to that location. Both tmpfs mounts disappear with the one-shot container. No application secrets are forwarded. The worker additionally denies Polyglot host access, IO, environment, native access, process creation, and threads; caps source at 20,000 characters, output at 16 KiB, JSON response at 128,000 bytes, and statements at one million. On timeout or interruption the backend kills its Docker CLI process and requests forced container removal; it logs if cleanup cannot be confirmed.

The Day 5 worker image and real backend-to-worker path were verified on Docker Desktop 29.8.2 with its WSL2 engine. Runtime probes confirmed UID 65534, a read-only root, no network interface beyond loopback, zero effective capabilities, `NoNewPrivs=1`, 128 MiB memory, 0.5 CPU, 32 processes, the noexec `/tmp`, writable UID-owned executable cache tmpfs, no host mounts or Docker socket, and container removal. These results describe this tested Docker Desktop setup; another daemon/runtime still needs its own verification. This prototype does not provide seccomp/AppArmor customization, request authentication, rate limiting, or durable job management. The GraalVM Context is a language-level restriction; only the separate container/JVM provides an OS process boundary.

The Polyglot API is the Java API used to discover engines and create guest-language contexts. An `Engine` shares runtime infrastructure and language installations; a `Context` is the isolated environment in which a language is initialized or code can execute. Execution contexts are not shared between requests. Host access, host class lookup, filesystem and socket IO, environment access, native access, process creation, guest threads, and polyglot access are disabled. Context output and error streams are captured in a bounded buffer. This configuration reduces access to host resources but is not a production security boundary for hostile code; stronger guarantees require process or container isolation.

The frontend is a React and TypeScript five-window studio matching the supplied light reference: Runtime Hub, Polyglot IDE, Sandbox Isolation, Zero-Copy Audit, and Database Integration. The IDE submits JavaScript to the execution API, then refreshes a paged MongoDB-backed execution history that can reopen source and delete individual records. Submitted source code, output, errors, and execution metadata are stored; users should not submit secrets. If the persistence write fails, the API returns HTTP 503 and does not report the execution as successfully saved. The Database Integration view renders `/api/database/status`, which performs a live MongoDB ping. Python and Ruby remain unavailable; audit measurements remain unavailable.

## MongoDB and execution records

Spring Data MongoDB requires `MONGODB_URI`; there is no unauthenticated URI fallback. Mongo client timeouts are 3 seconds for server selection/connect and 5 seconds for socket reads. The `executions` collection stores execution ID, language, success/error status, UTC completion time, duration, bounded output, guest error, and submitted source (already capped at 20,000 characters). No user credentials or environment variables are copied into a record. Guest execution errors returned by the worker are saved as records too. History GET and DELETE endpoints execute blocking Mongo calls on Reactor's bounded elastic scheduler. The Compose port is published on `127.0.0.1` only by default.

For local development, copy `.env.example` to `.env`, replace its sample password, then run `docker compose up -d mongodb`. A host-run backend must use a host-reachable `MONGODB_URI` with those credentials. `docker compose down` stops the service while retaining the named data volume; `docker compose down -v` deletes stored history. Configure `MONGODB_IMAGE`, `MONGO_PORT`, `MONGO_ROOT_USERNAME`, and `MONGO_ROOT_PASSWORD` through `.env`. Mongo status reports disconnected when a live ping fails. Execution requests cannot claim persistence success during an outage.

The end-to-end runbook and environment-specific verification results are in [mid-review-demo.md](mid-review-demo.md#end-to-end-docker-mongodb-and-history-runbook). On 2026-12-02, automated tests and Compose parsing passed, but the Docker Engine pipe was unavailable, so live MongoDB, worker, and restart persistence checks were not run.

## GraalVM and languages

The configured toolchain is JDK 25, not a GraalVM distribution. Maven uses `JAVA_HOME`, which must point to a JDK 25 installation. Polyglot API 24.1.2 and the Community JavaScript engine are Maven dependencies; the embedded JS runtime runs on the configured standard JDK. No GraalVM distribution or `gu` installer was detected. The live API check reported engine implementation `Interpreted` and engine version `Development Build`; these are the values returned by the embedded engine on this HotSpot setup, not a GraalVM distribution release number.

Only JavaScript is included in the build. Python and Ruby are candidates reported as not installed because their implementations are not included. If the whole engine fails to initialize, candidate languages are `NOT_CHECKED`; they are never mislabeled as not installed without inspecting a working engine. They are not supported until compatible runtime artifacts and any language-specific resources are added and verified. Adding the Polyglot API by itself does not install languages.

## Configuration

| Variable | Application | Default | Purpose |
| --- | --- | --- | --- |
| `SERVER_PORT` | Backend | `8080` | HTTP listen port |
| `SERVER_ADDRESS` | Backend | `127.0.0.1` | HTTP bind address. Set explicitly when a container/proxy deployment needs another interface. |
| `FRONTEND_ORIGIN` | Backend | `http://localhost:5173` | Single allowed browser origin for `/api/**` `GET`, `POST`, `DELETE`, and preflight `OPTIONS`. Allowed request headers are `Accept` and `Content-Type`. |
| `MONGODB_URI` | Backend | Required | MongoDB connection URI. Configure credentials through the environment; no unauthenticated fallback is provided. |
| `WORKER_IMAGE` | Backend | `polyglotmesh-js-worker:day5` | Docker worker image reference. Prefer a verified immutable digest outside local development. |
| `VITE_API_BASE_URL` | Frontend | `http://localhost:8080` | Backend origin used by the API client |

The frontend reads Vite variables at build time. Never place secrets in `VITE_*` variables because they are included in browser assets. The API has no authentication or authorization; localhost binding and CORS are not substitutes for authentication. Use only in a controlled local environment until production access controls exist. See [security.md](security.md).

## Development and checks

Run `mvn spring-boot:run` in `backend/`, then `npm ci` and `npm run dev` in `frontend/`. Run `mvn test` and `mvn package` for backend checks, and `npm test` and `npm run build` for frontend checks. Maven tests use `target/graal-cache` for GraalVM internal resources. At runtime, GraalVM uses its per-user resource cache by default; when the home directory is read-only, set `-Dpolyglot.engine.userResourceCache=<writable-path>` on the application JVM.

## Limitations

Execution enforces a 20,000 character source limit, a 64 KiB request-body codec limit, a 16 KiB captured output limit, a one-million statement limit per context, and (in Docker mode) a 20-second bounded container deadline. In-process development mode has a best-effort two-second context cancellation and does not supply a process boundary or hard memory quota. Context creation and cleanup are included in the reported duration. Only JavaScript is executable; Python and Ruby remain unavailable.
