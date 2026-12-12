# PolyglotMesh PDF Compliance Matrix

| PDF requirement | Existing implementation | Tests/evidence | Status | Missing or limitation |
|---|---|---|---|---|
| Spring Boot 3 WebFlux and GraalVM integration | Java 25.0.1, Spring Boot 3.4.5, GraalVM Polyglot 25.1.3, Docker and in-process providers | Maven compile/tests | PARTIAL | GraalPy in-process is implemented; Ruby and Java guest source remain unsupported |
| JavaScript execution | Docker and in-process GraalJS execution providers | Real Docker tests and in-process tests | COMPLETE | No zero-copy or native-executable claim |
| Python execution | Docker GraalPy worker plus in-process GraalPy 25.1.3 provider | Docker integration tests and same-JVM interop tests | COMPLETE | In-process mode is fallback/interpreted on this JDK; Docker is the untrusted-code boundary |
| Ruby execution | Pinned Ruby Docker worker | Ruby worker integration tests | COMPLETE | Same-JVM TruffleRuby coordinate is unavailable for GraalVM 25.1.3 |
| Ruby same-JVM execution | No implementation | Maven probes for `ruby`, `ruby-community`, and `truffleruby` 25.1.3 returned absent Maven Central artifacts | BLOCKED | Requires a supported TruffleRuby distribution/dependency line and GraalVM/JDK toolchain |
| Java host / guest integration | Java host application and fixed Java/HashMap/Python interoperability | `HashMapInteropServiceTest` | PARTIAL | Arbitrary Java guest source compilation/execution is not implemented |
| HashMap-to-Python sharing | `HashMapInteropService` binds the original Java `HashMap` to GraalPy; Python mutates `finalPrice` | `HashMapInteropServiceTest` verifies 90.0 | COMPLETE | Demonstration is fixed and restricted; not arbitrary user code |
| Context sandbox | Docker restrictions plus restricted in-process GraalJS/GraalPy contexts | Security and integration tests | COMPLETE | Context isolation is not OS isolation |
| Monaco IDE | Monaco React editor, Java/Python/JS/Ruby tabs, independent drafts | Vitest/build suites | COMPLETE | Java remains host-only |
| MongoDB persistence | Execution history, named script CRUD, database status | History/script/service tests | COMPLETE | MongoDB authentication/TLS/retention remain deployment responsibilities |
| Approved MongoDB data binding | Java reads `approved_pricing_records`, fixed GraalPy 25.1.3 transforms a safe host `List<HashMap>` | `DataBindingServiceTest` | COMPLETE | Arbitrary Mongo queries are intentionally not exposed |
| REST execution API | WebFlux controller, validation, bounded responses and provider reporting | Controller and service tests | COMPLETE | No authentication/authorization/rate limiting |
| Performance benchmark | Real in-process and Docker provider timers plus loopback HTTP mock endpoint | `BenchmarkServiceTest` and benchmark endpoint | COMPLETE | Docker measurements require a running daemon; memory/serialization/zero-copy are not measured |
| Zero-copy proof | Direct HashMap mutation is measured for interoperability, not memory-copy performance | `HashMapInteropServiceTest` and live `/api/interop/hashmap-python` | PARTIAL | No separate memory-transfer or serialization benchmark proves zero-copy |
| Native Image | Native Image toolchain is not installed | `native-image --version` failed/not found | BLOCKED | Requires GraalVM distribution with native-image and additional build verification |
| Frontend five-screen dashboard | Runtime, IDE, isolation, audit, database/script screens | 32 Vitest tests and Vite build | COMPLETE | Browser live integration requires running backend/MongoDB/Docker |

## Latest live verification

- Live backend health: `UP`.
- Live MongoDB: `CONNECTED` for `polyglotmesh`.
- Live Docker capability probe: JavaScript, Python and Ruby `AVAILABLE`.
- Live execution: JavaScript, Python and Ruby each returned successful bounded output.
- Live same-JVM HashMap demo returned `finalPrice = 90.0` after Java passed the original `HashMap` to GraalPy.
- Live approved MongoDB dataset returned three transformed rows through GraalPy.
- Live benchmark (2 warm-ups, 10 samples): in-process GraalJS median 38.68 ms / P95 64.35 ms; Docker JavaScript median 10.10 s / P95 10.49 s; loopback REST mock median 4.92 ms / P95 8.71 ms. These are infrastructure observations, not zero-copy proof.

## Same-JVM evidence

GraalPy Community 25.1.3 was added to the main backend. Real tests passed for Java `HashMap` mutation and approved MongoDB row transformation inside the Java process on Oracle JDK 25.0.1. This host uses the Truffle fallback runtime because JVMCI is not enabled, so no native/runtime-compilation or isolate claim is made.

## Ruby and Java guest status

Ruby 3.3.7 remains a verified Docker worker and is not embedded through TruffleRuby. Maven Central had no `org.graalvm.polyglot:ruby-community:25.1.3` coordinate in this environment. Arbitrary Java guest source remains unsupported because Java is the host application runtime.
