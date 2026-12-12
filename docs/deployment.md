# Deployment

## Supported local deployment

PolyglotMesh is designed for controlled local use. The default backend binds to `127.0.0.1:8080`, the frontend uses `http://localhost:5173`, and MongoDB publishes only on `127.0.0.1:27017`.

The API has no authentication or authorization. Do not expose it to an untrusted network.

## Prerequisites

- Windows 11 or a supported Linux environment
- JDK 25
- Maven 3.9 or newer
- Node.js 20.19 or newer
- Docker Desktop with a running Linux engine
- MongoDB container support

On Windows, run the repository setup script before Maven:

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
. .\scripts\setup-polyglotmesh-env.ps1
java -version
mvn.cmd -version
```

## MongoDB

Copy `.env.example` to `.env` and replace the placeholder password. Never commit `.env`.

```powershell
docker compose up -d mongodb
docker compose ps
```

Configure the host-run backend:

```powershell
$env:MONGODB_URI="mongodb://polyglotmesh:<local-password>@127.0.0.1:27017/polyglotmesh?authSource=admin"
```

Stop MongoDB without deleting data:

```powershell
docker compose down
```

Delete stored data only when explicitly intended:

```powershell
docker compose down -v
```

## Worker images

Build the JavaScript, Python and Ruby worker images:

```powershell
Set-Location backend
mvn.cmd clean package dependency:copy-dependencies
Set-Location ..
docker build -f backend/Dockerfile.worker -t polyglotmesh-js-worker:day5 .
docker build -f backend/Dockerfile.python-worker -t polyglotmesh-python-worker:day19 .
docker build -f backend/Dockerfile.ruby-worker -t polyglotmesh-ruby-worker:day20 .
```

The image references are configurable with `WORKER_IMAGE`, `PYTHON_WORKER_IMAGE`, and `RUBY_WORKER_IMAGE`.

## Backend

```powershell
Set-Location backend
mvn.cmd spring-boot:run
```

Important variables:

| Variable | Default | Purpose |
|---|---|---|
| `SERVER_PORT` | `8080` | HTTP port |
| `SERVER_ADDRESS` | `127.0.0.1` | HTTP interface |
| `FRONTEND_ORIGIN` | `http://localhost:5173` | Allowed browser origin |
| `EXECUTION_PROVIDER` | `docker` | `docker` or `in-process` |
| `MONGODB_URI` | localhost unauthenticated URI | MongoDB connection |
| `WORKER_IMAGE` | `polyglotmesh-js-worker:day5` | JavaScript worker |
| `PYTHON_WORKER_IMAGE` | `polyglotmesh-python-worker:day19` | Python worker |
| `RUBY_WORKER_IMAGE` | `polyglotmesh-ruby-worker:day20` | Ruby worker |

Use `EXECUTION_PROVIDER=in-process` only for local development. It supports JavaScript and fixed GraalPy interoperability workflows, but it does not provide container isolation.

## Frontend

```powershell
Set-Location frontend
npm.cmd ci
npm.cmd run dev
```

Copy `frontend/.env.example` to `frontend/.env.local` if the backend is not on port 8080. `VITE_*` values are public browser configuration and must not contain secrets.

## Verification

```powershell
Invoke-RestMethod http://127.0.0.1:8080/api/health
Invoke-RestMethod http://127.0.0.1:8080/api/database/status
Invoke-RestMethod http://127.0.0.1:8080/api/runtime/capabilities
```

## Native Image

Native Image is not enabled in the current repository because the active JDK 25 installation does not provide `native-image` and no supported GraalVM distribution is available in the environment. Do not report the native executable as built or verified. A supported GraalVM JDK with Native Image and the platform build toolchain must be used in a reproducible environment; add Maven Native Build Tools configuration and run health/integration smoke tests against the generated executable before claiming completion.
