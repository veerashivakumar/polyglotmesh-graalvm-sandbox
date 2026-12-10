package com.infotactsolutions.polyglotmesh.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ContainerExecutionProviderTest {
    private static final String EXECUTION_ID = "00000000-0000-0000-0000-000000000001";

    @Test
    void startsWorkerWithRestrictedContainerSettingsAndConfiguredImage() throws Exception {
        var response = new ExecutionResponse(EXECUTION_ID, "javascript", ExecutionResponse.Status.SUCCESS, "2", null, 2);
        var process = new FakeProcess(new ObjectMapper().writeValueAsBytes(response), 0, true, false);
        var arguments = new ArrayList<String[]>();
        var provider = new ContainerExecutionProvider(new ObjectMapper(), args -> {
            arguments.add(args);
            return process;
        }, "worker@sha256:0123456789abcdef", "python@sha256:abcdef0123456789", ignored -> { });

        assertThat(provider.execute("javascript", "1 + 1")).isEqualTo(response);
        assertThat(arguments).hasSize(1);
        assertThat(arguments.get(0)).contains(
                "--rm", "-i", "--network=none", "--read-only", "--cap-drop=ALL",
                "--security-opt=no-new-privileges", "--memory=128m", "--cpus=0.50",
                "--pids-limit=32", "--user=65534:65534",
                "--tmpfs=/tmp:rw,noexec,nosuid,size=16m",
                "--tmpfs=/graal-cache:rw,exec,nosuid,nodev,size=32m,uid=65534,gid=65534,mode=0700",
                "worker@sha256:0123456789abcdef");
        assertThat(java.util.Arrays.asList(arguments.get(0)))
                .noneMatch(value -> value.contains("docker.sock") || value.equals("--network=host"));
    }

    @Test
    void requestsContainerCleanupWhenExecutionTimesOut() {
        var process = new FakeProcess(new byte[0], 0, false, false);
        var removed = new ArrayList<String>();
        var provider = new ContainerExecutionProvider(new ObjectMapper(), ignored -> process,
                "worker:test", removed::add);

        assertThatThrownBy(() -> provider.execute("javascript", "while (true) {}"))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT));
        assertThat(process.isAlive()).isFalse();
        assertThat(removed).hasSize(1);
        assertThat(removed.get(0)).startsWith("polyglotmesh-worker-");
    }

    @Test
    void reportsWorkerFailureWithoutReturningAResult() {
        var process = new FakeProcess(new byte[0], 1, true, false);
        var provider = new ContainerExecutionProvider(new ObjectMapper(), ignored -> process,
                "worker:test", ignored -> { });

        assertThatThrownBy(() -> provider.execute("javascript", "1"))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    @Test
    void rejectsMalformedAndUnexpectedWorkerResponsesAndRequestsCleanup() throws Exception {
        var malformed = new FakeProcess("not-json".getBytes(java.nio.charset.StandardCharsets.UTF_8), 0, true, false);
        var malformedRemoved = new ArrayList<String>();
        var malformedProvider = new ContainerExecutionProvider(new ObjectMapper(), ignored -> malformed,
                "worker:test", malformedRemoved::add);

        assertThatThrownBy(() -> malformedProvider.execute("javascript", "1"))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
        assertThat(malformedRemoved).hasSize(1);

        var wrongLanguage = new ExecutionResponse(EXECUTION_ID, "python",
                ExecutionResponse.Status.SUCCESS, "", null, 1);
        var unexpected = new FakeProcess(new ObjectMapper().writeValueAsBytes(wrongLanguage), 0, true, false);
        var unexpectedRemoved = new ArrayList<String>();
        var unexpectedProvider = new ContainerExecutionProvider(new ObjectMapper(), ignored -> unexpected,
                "worker:test", unexpectedRemoved::add);

        assertThatThrownBy(() -> unexpectedProvider.execute("javascript", "1"))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
        assertThat(unexpectedRemoved).hasSize(1);
    }

    @Test
    void acceptsBoundedOutputWhoseJsonEscapingExceedsTheOldResponseLimit() throws Exception {
        var response = new ExecutionResponse(EXECUTION_ID, "javascript", ExecutionResponse.Status.SUCCESS,
                "\u0000".repeat(12_000), null, 2);
        var process = new FakeProcess(new ObjectMapper().writeValueAsBytes(response), 0, true, false);
        var provider = new ContainerExecutionProvider(new ObjectMapper(), ignored -> process,
                "worker:test", ignored -> { });

        assertThat(provider.execute("javascript", "1")).isEqualTo(response);
    }

    @Test
    void restoresInterruptAndRequestsContainerCleanup() {
        var process = new FakeProcess(new byte[0], 0, false, true);
        var removed = new ArrayList<String>();
        var provider = new ContainerExecutionProvider(new ObjectMapper(), ignored -> process,
                "worker:test", removed::add);

        try {
            assertThatThrownBy(() -> provider.execute("javascript", "1"))
                    .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                            assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
            assertThat(removed).hasSize(1);
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void sendsPythonToWorkerAndAcceptsOnlyMatchingLanguageResponse() throws Exception {
        var response = new ExecutionResponse(EXECUTION_ID, "python", ExecutionResponse.Status.SUCCESS, "1\n", null, 2);
        var process = new FakeProcess(new ObjectMapper().writeValueAsBytes(response), 0, true, false);
        var arguments = new ArrayList<String[]>();
        var provider = new ContainerExecutionProvider(new ObjectMapper(), args -> {
            arguments.add(args);
            return process;
        },
                "js-worker:test", "python-worker:test", ignored -> { });

        assertThat(provider.execute("python", "print(1)")).isEqualTo(response);
        assertThat(arguments.get(0)).contains("--memory=128m", "--cpus=0.50", "--pids-limit=32",
                "--network=none", "--read-only", "--cap-drop=ALL", "python-worker:test");
        assertThat(java.util.Arrays.asList(arguments.get(0))).noneMatch(value -> value.startsWith("--tmpfs=/graal-cache"));
        assertThat(new ObjectMapper().readTree(process.stdin.toByteArray()).get("language").asText()).isEqualTo("python");
        assertThat(new ObjectMapper().readTree(process.stdin.toByteArray()).get("code").asText()).isEqualTo("print(1)");
    }

    private static final class FakeProcess extends Process {
        private final InputStream stdout;
        private final InputStream stderr = new ByteArrayInputStream(new byte[0]);
        private final ByteArrayOutputStream stdin = new ByteArrayOutputStream();
        private final int exitCode;
        private final boolean completes;
        private final boolean interruptWait;
        private boolean alive = true;

        FakeProcess(byte[] stdout, int exitCode, boolean completes, boolean interruptWait) {
            this.stdout = new ByteArrayInputStream(stdout);
            this.exitCode = exitCode;
            this.completes = completes;
            this.interruptWait = interruptWait;
        }

        @Override public OutputStream getOutputStream() { return stdin; }
        @Override public InputStream getInputStream() { return stdout; }
        @Override public InputStream getErrorStream() { return stderr; }
        @Override public int waitFor() {
            alive = false;
            return exitCode;
        }
        @Override public boolean waitFor(long timeout, TimeUnit unit) throws InterruptedException {
            if (interruptWait) throw new InterruptedException("test interrupt");
            if (completes) alive = false;
            return completes;
        }
        @Override public int exitValue() {
            if (alive) throw new IllegalThreadStateException("process is still running");
            return exitCode;
        }
        @Override public void destroy() { alive = false; }
        @Override public Process destroyForcibly() {
            alive = false;
            return this;
        }
        @Override public boolean isAlive() { return alive; }
    }
}
