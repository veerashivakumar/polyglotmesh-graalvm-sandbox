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

Maven probes for `org.graalvm.polyglot:ruby:25.1.3`, `ruby-community:25.1.3`, and `truffleruby:25.1.3` did not resolve Maven Central artifacts. A same-JVM Ruby implementation was not fabricated.

## Native Image

Native Image is not configured or built. `native-image` is unavailable and the current Java installation is not a GraalVM distribution. A compatible GraalVM distribution and native toolchain are required before this requirement can be verified.

The 2026-12-12 environment check confirmed Java 25.0.1 and Docker 29.8.2, but no `native-image` or GraalVM Native Build Tools profile was available in the executable distribution. Native Image remains blocked, not complete.

## Zero-copy

Direct Java `HashMap` mutation by GraalPy is verified. It does not prove general memory sharing, zero-copy performance or the absence of a language-interoperability bridge.

## Benchmark

Docker, in-process and loopback HTTP measurements are real timing observations for the configured machine. They are not guarantees for another host. Docker benchmark samples include container and process startup overhead. Guest execution duration and total timing are reported separately.

## MongoDB

MongoDB credentials and TLS, retention, backup and encryption-at-rest are deployment concerns. The Compose setup publishes only to loopback. Execution history contains source and output in plaintext; do not submit secrets.

## Security

Docker containers provide OS-level isolation. GraalVM contexts provide language-level restrictions but are not a substitute for Docker isolation. The backend has source/output limits and worker timeouts, but production deployment still requires authentication, rate limiting, stricter network controls and infrastructure-level hardening.
