# Known limitations

## Authentication

The API has no authentication, authorization, tenant isolation or rate limiting. It is a controlled local demonstration, not a public execution service.

## Same-JVM guest languages

- JavaScript executes in-process through GraalJS.
- Python executes in-process through GraalPy 25.1.3.
- Ruby does not execute in-process. It remains available only through the pinned Ruby Docker worker.
- Arbitrary Java guest source is not implemented. Java is the host application language.

The host JDK 25.0.1 used by the project reports fallback Truffle interpretation because JVMCI is not enabled. This is not a runtime-compilation or native-code performance claim.

## Ruby dependency

Maven Central metadata for `org.graalvm.polyglot:ruby-community` has releases through 25.0.0 and no 25.1.3 release. Direct POM probes for 25.1.3 returned HTTP 404. The host JDK is Oracle JDK 25.0.1, not a GraalVM JDK. Combining a 25.0.0 Ruby artifact with the project's 25.1.3 Polyglot core would not be a verified supported integration, so no same-JVM Ruby dependency was added.

## Native Image

Native Image configuration is present behind the Maven `native` profile using Native Build Tools 0.11.3. Oracle GraalVM JDK 25.0.4 was downloaded and `native-image.cmd --version` reported Native Image 25.0.4. The real `mvn ... native:compile` attempt reached the native-image builder, but failed with:

`Error: Failed to find a suitable version of Visual Studio with 'vswhere.exe'. Please make sure that Visual Studio 2022 version 17.6.0 or later is installed.`

Visual Studio Build Tools 2022 installation was attempted and its installer exited with code `2148734267`. No native executable or native smoke test is available in this environment. Native Image remains BLOCKED, not complete.

## Zero-copy

Direct Java `HashMap` mutation by GraalPy is verified: the original bound Java object is changed by GraalPy and observed from Java in two focused tests. This proves direct host-object interoperability without JSON serialization. It does not prove physical zero-copy memory sharing or eliminate language-interoperability bridge costs.

## Benchmark

Docker, in-process and loopback HTTP measurements are real timing observations for the configured machine. They are not guarantees for another host. Docker benchmark samples include container and process startup overhead. Guest execution duration and total timing are reported separately.

## MongoDB

MongoDB credentials and TLS, retention, backup and encryption-at-rest are deployment concerns. The Compose setup publishes only to loopback. Execution history contains source and output in plaintext; do not submit secrets.

## Security

Docker containers provide OS-level isolation. GraalVM contexts provide language-level restrictions but are not a substitute for Docker isolation. The backend has source/output limits and worker timeouts, but production deployment still requires authentication, rate limiting, stricter network controls and infrastructure-level hardening.
