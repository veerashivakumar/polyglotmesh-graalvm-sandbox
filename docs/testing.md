# Testing

## Backend

Use Java 25 and the repository setup script:

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
. .\scripts\setup-polyglotmesh-env.ps1
Set-Location backend
mvn.cmd clean verify
```

The final clean verification run passed 61 tests with 0 failures and 0 errors.

The suite includes:

- Request validation and API error handling
- JavaScript, Python and Ruby Docker worker tests
- In-process GraalJS and GraalPy execution
- Java `HashMap` interoperability
- MongoDB data-binding transformation
- Execution history and named script CRUD
- Docker output, timeout and cleanup behavior
- Runtime capability reporting
- Benchmark reporting
- CORS and database status tests

## Frontend

```powershell
Set-Location frontend
npm.cmd test
npm.cmd run build
```

The final frontend verification passed 32 Vitest tests and the TypeScript/Vite production build.

## Docker live verification

Build and verify the worker images before Docker execution:

```powershell
docker images --format "{{.Repository}}:{{.Tag}} {{.ID}}" | findstr /I polyglotmesh
docker compose ps
```

## Live API smoke

Start MongoDB and the backend, then run:

```powershell
Invoke-RestMethod http://127.0.0.1:8080/api/health
Invoke-RestMethod http://127.0.0.1:8080/api/runtime/capabilities
Invoke-RestMethod http://127.0.0.1:8080/api/database/status
Invoke-RestMethod http://127.0.0.1:8080/api/interop/hashmap-python
Invoke-RestMethod "http://127.0.0.1:8080/api/data-binding/execute?dataset=standard-pricing"
Invoke-RestMethod http://127.0.0.1:8080/api/benchmarks/comparison
```

Execute JavaScript, Python and Ruby using `POST /api/executions` JSON bodies. Delete temporary verification records and scripts after live smoke tests.

## Environment-dependent limitations

- Native Image tests require a GraalVM distribution and `native-image`.
- Ruby same-JVM tests require a supported and available TruffleRuby dependency; it is not currently available as a Maven coordinate.
- Live Docker tests require Docker Desktop to expose a usable engine.

## Final recorded live smoke

- Backend health: `UP`.
- MongoDB status: `CONNECTED`.
- Runtime: initialized at GraalVM Polyglot 25.1.3.
- Active provider: `docker`.
- JavaScript, Python and Ruby: `AVAILABLE`.
- Live Java `HashMap` mutation: `finalPrice` changed from `0.0` to `90.0`.
- Live approved dataset: 3 rows transformed.
- MongoDB container: healthy.

The latest Docker benchmark test used 10 executions and passed 10 successes. Median: `9133.5 ms`; range: `8704`–`9562 ms`; mean: `9111.3 ms`.
