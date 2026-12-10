package com.infotactsolutions.polyglotmesh.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class PythonWorkerIntegrationTest {
    private final ContainerExecutionProvider provider =
            new ContainerExecutionProvider(new ObjectMapper(), "polyglotmesh-js-worker:day5");

    @BeforeEach
    void requirePythonWorkerImage() throws Exception {
        assumeTrue(imageExists("polyglotmesh-python-worker:day19"),
                "Real Python worker tests require the built GraalPy worker image.");
    }

    @Test
    void executesPythonAndReturnsItsActualOutput() {
        var result = provider.execute("python", "print(6 * 7)");

        assertThat(result.language()).isEqualTo("python");
        assertThat(result.status()).isEqualTo(ExecutionResponse.Status.SUCCESS);
        assertThat(result.output().trim()).isEqualTo("42");
    }

    @Test
    void returnsPythonSyntaxAndRuntimeErrorsWithoutStackTraces() {
        var syntax = provider.execute("python", "if True print('broken')");
        var runtime = provider.execute("python", "1 / 0");

        assertThat(syntax.status()).isEqualTo(ExecutionResponse.Status.ERROR);
        assertThat(syntax.error()).contains("Python syntax error").doesNotContain("Traceback");
        assertThat(runtime.status()).isEqualTo(ExecutionResponse.Status.ERROR);
        assertThat(runtime.error()).contains("Python execution failed", "ZeroDivisionError").doesNotContain("Traceback");
    }

    @Test
    void enforcesPythonOutputFilesystemAndNetworkRestrictions() {
        var output = provider.execute("python", "print('x' * 20_000)");
        var filesystem = provider.execute("python",
                "try:\n    open('/app/worker.py', 'w').write('changed')\nexcept OSError:\n    print('write blocked')");
        var network = provider.execute("python",
                "import socket\ntry:\n    socket.create_connection(('1.1.1.1', 53), timeout=1)\nexcept OSError:\n    print('network blocked')");

        assertThat(output.output().length()).isLessThanOrEqualTo(16_384);
        assertThat(output.output()).startsWith("x").endsWith("[output truncated]");
        assertThat(filesystem.status()).isEqualTo(ExecutionResponse.Status.SUCCESS);
        assertThat(filesystem.output()).contains("write blocked");
        assertThat(network.status()).isEqualTo(ExecutionResponse.Status.SUCCESS);
        assertThat(network.output()).contains("network blocked");
    }

    @Test
    void killsLongRunningPythonWorkerAtTheContainerDeadline() {
        assertThatThrownBy(() -> provider.execute("python", "import time\ntime.sleep(30)"))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT));
    }

    private static boolean imageExists(String image) throws IOException, InterruptedException {
        Process process = new ProcessBuilder("docker", "image", "inspect", image)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        if (!process.waitFor(5, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            return false;
        }
        return process.exitValue() == 0;
    }
}
