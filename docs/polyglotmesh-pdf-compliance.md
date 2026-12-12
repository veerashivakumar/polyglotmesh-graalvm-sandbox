# PolyglotMesh PDF Compliance Matrix

| PDF requirement | Existing implementation | Tests/evidence | Status | Missing or limitation |
|---|---|---|---|---|
| Spring Boot 3 WebFlux and GraalVM integration | Java 25.0.1, Spring Boot 3.4.5, GraalVM Polyglot 25.1.3, Docker and in-process providers | Maven compile/tests | PARTIAL | GraalPy in-process is implemented; Ruby and Java guest source remain unsupported |
| JavaScript execution | Docker and in-process GraalJS execution providers | Real Docker tests and in-process tests | COMPLETE | No zero-copy or native-executable claim |
| Python execution | Docker GraalPy worker plus in-process GraalPy 25.1.3 provider | Docker integration tests and same-JVM interop tests | COMPLETE | In-process mode is fallback/interpreted on this JDK; Docker is the untrusted-code boundary |
| Ruby execution | Pinned Ruby Docker worker | Ruby worker integration tests | COMPLETE | Same-JVM TruffleRuby coordinate is unavailable for GraalVM 25.1.3 |
| Ruby same-JVM execution | No implementation | Maven Central metadata confirms `ruby-community` exists only through 25.0.0; no 25.1.3 POM/artifact exists; the host is Oracle JDK 25.0.1 rather than a GraalVM JDK | BLOCKED | Requires a supported TruffleRuby distribution/dependency line matching the host GraalVM/JDK toolchain |
| Java host / guest integration | Java host application and fixed Java/HashMap/Python interoperability | `HashMapInteropServiceTest` | PARTIAL | Arbitrary Java guest source compilation/execution is not implemented |
| HashMap-to-Python sharing | `HashMapInteropService` binds the original Java `HashMap` to GraalPy; Python mutates `finalPrice` | `HashMapInteropServiceTest` verifies 90.0 | COMPLETE | Demonstration is fixed and restricted; not arbitrary user code |
| Context sandbox | Docker restrictions plus restricted in-process GraalJS/GraalPy contexts | Security and integration tests | COMPLETE | Context isolation is not OS isolation |
| Monaco IDE | Monaco React editor, Java/Python/JS/Ruby tabs, independent drafts | Vitest/build suites | COMPLETE | Java remains host-only |
| MongoDB persistence | Execution history, named script CRUD, database status | History/script/service tests | COMPLETE | MongoDB authentication/TLS/retention remain deployment responsibilities |
| Approved MongoDB data binding | Java reads `approved_pricing_records`, fixed GraalPy 25.1.3 transforms a safe host `List<HashMap>` | `DataBindingServiceTest` | COMPLETE | Arbitrary Mongo queries are intentionally not exposed |
| REST execution API | WebFlux controller, validation, bounded responses and provider reporting | Controller and service tests | COMPLETE | No authentication/authorization/rate limiting |
| Performance benchmark | Real in-process and Docker provider timers plus loopback HTTP mock endpoint | `BenchmarkServiceTest` and benchmark endpoint | COMPLETE | Docker measurements require a running daemon; memory/serialization/zero-copy are not measured |
| Zero-copy proof | Direct Java `HashMap` binding is mutated by GraalPy and observed by Java without JSON serialization | `HashMapInteropServiceTest` (2 tests) and live `/api/interop/hashmap-python` | PARTIAL | Direct shared-object interoperability is demonstrated; this does not prove physical zero-copy memory sharing or eliminate all bridge costs |
| Native Image | Maven Native Build Tools 0.11.3 `native` profile added; GraalVM JDK 25.0.4 Native Image launcher verified | `mvn ... native:compile` reached the builder but failed: no suitable Visual Studio 2022/MSVC toolchain (`vswhere.exe`) | BLOCKED | Requires Visual Studio 2022 17.6+ with C++ tools, then native build and smoke verification |
| Frontend five-screen dashboard | Runtime, IDE, isolation, audit, database/script screens | 32 Vitest tests and Vite build | COMPLETE | Browser live integration requires running backend/MongoDB/Docker |

## Final live evidence (2026-12-12)

- Backend Maven verification: 62 tests passed, 0 failures, 0 errors.
- Frontend: 32 Vitest tests passed and the Vite/TypeScript production build passed.
- Live backend health: `UP`.
- Live MongoDB status: `CONNECTED`.
- Live runtime capability: JavaScript, Python and Ruby `AVAILABLE`.
- Live JavaScript, Python and Ruby executions returned real `SUCCESS` results.
- Live JavaScript infinite-loop source was terminated by the GraalJS statement limit.
- Live Python network attempt was blocked and reported `network blocked`.
- Live HashMap demonstration mutated `finalPrice` from `0.0` to `90.0`.
- Live approved dataset transformation returned three rows.
- Live named-script create, update, read and delete succeeded.
- Live Docker benchmark values are recorded in `docs/testing.md`; they are timing observations, not zero-copy proof.

## Latest live verification

- Live backend health: `UP`.
- Live MongoDB: `CONNECTED` for `polyglotmesh`.
- Live Docker capability probe: JavaScript, Python and Ruby `AVAILABLE`.
- Live execution: JavaScript, Python and Ruby each returned successful bounded output.
- Live same-JVM HashMap demo returned `finalPrice = 90.0` after Java passed the original `HashMap` to GraalPy.
- Live approved MongoDB dataset returned three transformed rows through GraalPy.
- Live benchmark (2 warm-ups, 10 samples on 2026-12-12): in-process GraalJS median 6.136 ms / P95 7.791 ms; Docker JavaScript median 9719.391 ms / P95 11110.292 ms; loopback REST mock median 4.002 ms / P95 5.973 ms. These are infrastructure observations, not zero-copy proof.

## Same-JVM evidence

GraalPy Community 25.1.3 was added to the main backend. Real tests passed for Java `HashMap` mutation and approved MongoDB row transformation inside the Java process on Oracle JDK 25.0.1. This host uses the Truffle fallback runtime because JVMCI is not enabled, so no native/runtime-compilation or isolate claim is made.

## Ruby and Java guest status

Ruby 3.3.7 remains a verified Docker worker and is not embedded through TruffleRuby. Maven Central had no `org.graalvm.polyglot:ruby-community:25.1.3` coordinate in this environment. Arbitrary Java guest source remains unsupported because Java is the host application runtime.
