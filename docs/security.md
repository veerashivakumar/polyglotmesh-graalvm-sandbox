# PolyglotMesh security posture

## Scope and trust boundaries

PolyglotMesh is a controlled local demonstration and development application, not a public code-execution service. JavaScript submitted through the browser or API is untrusted. The browser, backend, Docker daemon/host, worker image, and MongoDB are separate trust zones:

- The React app treats source and execution output as text. It has no embedded credentials.
- The Spring Boot API validates execution inputs and starts the worker. By default it listens only on `127.0.0.1`; operators can override this with `SERVER_ADDRESS`.
- Docker and its host kernel enforce the worker's process and resource boundary. The daemon and host remain trusted infrastructure.
- MongoDB stores submitted source, output, errors, and execution metadata. Anyone with database or API access may be able to read sensitive execution history.

The API currently has **no authentication, authorization, per-user history isolation, or rate limiting**. CORS is a browser policy, not an access-control mechanism. Localhost binding reduces accidental LAN exposure by default, but an operator who binds the API to a network interface must put it behind an authenticated, authorized, rate-limited gateway before use by untrusted clients. Do not deploy it as a public execution service.

## Implemented controls

- The default execution provider starts one Docker worker per request; Docker startup/worker errors fail as HTTP errors and do not fall back to in-process execution.
- The worker gets JSON via stdin and returns bounded JSON via stdout. Guest code does not receive application environment variables, host mounts, or a Docker socket.
- The Docker invocation requests `--network=none`, a read-only root filesystem, all Linux capabilities dropped, `no-new-privileges`, UID/GID `65534`, 128 MiB memory, 0.50 CPU, 32 processes, a 16 MiB noexec/nosuid `/tmp`, and a 32 MiB worker-owned Graal resource-cache tmpfs. Docker's default seccomp profile is not explicitly overridden. No project directory or host filesystem is mounted.
- The backend bounds source to 20,000 characters, request-body buffering to 64 KiB, worker response data to 128,000 bytes (including JSON escaping), and worker execution to 20 seconds. The worker caps captured guest output at 16 KiB and GraalJS execution at one million statements. History pages are limited to 100 records and page offsets to page 10,000.
- GraalJS contexts disable host access and class lookup, IO, environment access, native access, process/thread creation, and polyglot access. The explicitly selected `in-process` provider is development-only and does not provide an OS process boundary.
- Completed records are validated before persistence. MongoDB connection configuration must be supplied through `MONGODB_URI`; the sample `.env.example` contains placeholders, not production credentials. Mongo client connection/read timeouts are bounded. The Compose MongoDB port is bound to loopback.
- CORS allows one configured origin and only the methods/headers needed by the app. Internal exception text is omitted from unexpected-error responses; database and worker errors returned to clients use generic messages.
- A failed history write returns HTTP 503 rather than reporting a saved result. A guest execution may already have run before that persistence error, so clients must not assume a 503 means the guest did not execute and automatic retries are not performed.
- Frontend dependencies are pinned to the exact versions already recorded in the tracked lockfile. User source and output are rendered as React text, not injected HTML.

## Verification status

### Tested

- Backend unit tests cover request validation, persisted-record bounds/identifiers, history pagination and Mongo failure mapping, error redaction, CORS allow/deny behavior, guest host/IO restrictions, output bounds, and Docker worker timeout/failure/cleanup requests.
- Frontend tests/build validate the API error handling and UI behavior. The frontend build includes TypeScript checking.
- `docker-compose.yml` was inspected and its port binding is configured to localhost.

### Inspected but not dynamically verified in this environment

- The current Docker Engine is unavailable (the Docker Desktop Linux-engine named pipe could not be opened). Therefore this run cannot verify Docker's effective network namespace, seccomp profile, filesystem/mount view, capabilities, resource enforcement, image contents, or daemon-side cleanup.
- The repository's earlier mid-review runbook records a successful Docker Desktop 29.8.2/WSL2 execution and probes of the worker restrictions. That is historical evidence for that setup, not a fresh verification of the current machine or another Docker daemon.
- Host firewall rules, MongoDB network reachability outside this Compose configuration, deployed environment variables, TLS termination, and any external proxy/authentication settings are not observable from this repository.

### Known implementation limits

- The worker image is locally built from `backend/Dockerfile.worker` and defaults to the mutable tag `polyglotmesh-js-worker:day5`. `WORKER_IMAGE` can select an alternate tag or digest, but no image digest is currently enforced and the Temurin base image is referenced by a mutable tag.
- Docker cleanup is requested with `docker rm --force` after timeout/interruption; the backend logs when it cannot confirm that request. No software can guarantee daemon-side cleanup while Docker itself is unavailable.
- Requests are independent executions, not idempotent jobs. A client retry can run the same source again. There is no durable job queue, per-user quota, or concurrency/rate limit.
- History contains source and output in plaintext in MongoDB. MongoDB authentication, encryption at rest, retention, backups, and access controls depend on operator configuration and are not implemented by the application.
- The GraalVM context restrictions are defense in depth, not a substitute for OS/container isolation. The Docker host kernel/daemon and worker image remain part of the trusted computing base.

## Production hardening required

Before any network-facing or multi-user deployment:

1. Add authentication and authorization, ownership/tenant isolation for history reads/deletes, and request quotas/rate limits. Do not rely on CORS.
2. Terminate TLS at a trusted ingress and restrict backend, Docker daemon, and MongoDB network access. Set `SERVER_ADDRESS` and `FRONTEND_ORIGIN` deliberately.
3. Pin the worker and base images by verified digest, record image provenance/SBOM, and rebuild from an audited supply chain.
4. Evaluate a stricter, explicitly managed seccomp/AppArmor or equivalent policy and verify it against the target runtime.
5. Define history retention, encryption-at-rest, backup, and deletion policies. Treat source, output, and guest errors as potentially sensitive.
6. Add operational controls for concurrency, execution quotas, idempotency, durable job status, and monitored cleanup failures.
7. Test the complete deployment on the actual Docker daemon, host kernel, MongoDB configuration, and network boundary. The checks in this repository do not establish production security.
