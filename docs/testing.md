# Testing

## Backend

Use Java 25 and the repository setup script:

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
. .\scripts\setup-polyglotmesh-env.ps1
Set-Location backend
mvn.cmd clean verify
```

The final clean verification run on 2026-12-12 passed 62 tests with 0 failures and 0 errors.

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

- Native Image build: Oracle GraalVM JDK 25.0.4 and Native Build Tools 0.11.3 were tested. `native:compile` reached Native Image but was blocked because no suitable Visual Studio 2022/MSVC toolchain was detected (`vswhere.exe` and Visual Studio 2022 17.6+ required).
- Ruby same-JVM tests require a supported and available TruffleRuby dependency; it is not currently available as a Maven coordinate.
- Live Docker tests require Docker Desktop to expose a usable engine.

## Final recorded live smoke

- Backend health: `UP`.
- MongoDB status: `CONNECTED`.
- Runtime: initialized at GraalVM Polyglot 25.1.3.
- Active provider: `docker`.
- JavaScript, Python and Ruby: `AVAILABLE`.
- Live Java `HashMap` mutation: `finalPrice` changed from `0.0` to `90.0`.
- `HashMapInteropServiceTest`: 2 tests passed, including direct mutation of the original Java `HashMap` bound to GraalPy.
- Live approved dataset: 3 rows transformed.
- MongoDB container: healthy.
- Live JavaScript execution returned status `SUCCESS` with output `42\n42`.
- Live Python execution returned status `SUCCESS` with output `42\n`.
- Live Ruby execution returned status `SUCCESS` with output `42\n`.
- Live JavaScript infinite-loop execution was rejected by the GraalJS statement limit.
- Live Python outbound socket attempt was blocked and returned `network blocked`.
- Live named-script create, update, get and delete operations passed with `sourceCode`.
- Live execution history returned persisted source and records after real guest executions.
- Live benchmark on 2026-12-12: in-process GraalJS median 6.136 ms / P95 7.791 ms; Docker JavaScript median 9719.391 ms / P95 11110.292 ms; loopback HTTP median 4.002 ms / P95 5.973 ms.

The 2026-12-12 Docker benchmark used 10 executions and passed 10 successes. Docker JavaScript median: `9719.391 ms`; P95: `11110.292 ms`.
