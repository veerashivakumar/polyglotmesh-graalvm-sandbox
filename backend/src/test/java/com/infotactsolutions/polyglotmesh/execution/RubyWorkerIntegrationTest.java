package com.infotactsolutions.polyglotmesh.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class RubyWorkerIntegrationTest {
    private final ContainerExecutionProvider provider =
            new ContainerExecutionProvider(new ObjectMapper(), "polyglotmesh-js-worker:day5");

    @BeforeEach
    void requireRubyWorkerImage() throws Exception {
        assumeTrue(imageExists("polyglotmesh-ruby-worker:day20"),
                "Real Ruby worker tests require the built Ruby worker image.");
    }

    @Test
    void executesRubyAndReturnsItsActualOutput() {
        var result = provider.execute("ruby", "puts 6 * 7");

        assertThat(result.language()).isEqualTo("ruby");
        assertThat(result.status()).isEqualTo(ExecutionResponse.Status.SUCCESS);
        assertThat(result.output().trim()).isEqualTo("42");
    }

    @Test
    void capturesRubyStandardOutputAndStandardErrorSeparately() {
        var result = provider.execute("ruby", "puts 'visible output'; warn 'diagnostic output'");

        assertThat(result.status()).isEqualTo(ExecutionResponse.Status.SUCCESS);
        assertThat(result.output().trim()).isEqualTo("visible output");
        assertThat(result.stderr()).contains("diagnostic output");
        assertThat(result.error()).isNull();
    }

    @Test
    void returnsRubySyntaxAndRuntimeErrorsWithoutStackTraces() {
        var syntax = provider.execute("ruby", "def broken(");
        var runtime = provider.execute("ruby", "raise 'guest failure'");

        assertThat(syntax.status()).isEqualTo(ExecutionResponse.Status.ERROR);
        assertThat(syntax.error()).contains("Ruby syntax error");
        assertThat(runtime.status()).isEqualTo(ExecutionResponse.Status.ERROR);
        assertThat(runtime.error()).contains("Ruby execution failed", "guest failure");
    }

    @Test
    void enforcesOutputFilesystemAndNetworkRestrictions() {
        var output = provider.execute("ruby", "puts 'x' * 20_000");
        var filesystem = provider.execute("ruby",
                "begin\n File.write('/app/worker.rb', 'changed')\nrescue StandardError\n puts 'write blocked'\nend");
        var network = provider.execute("ruby",
                "begin\n require 'socket'; TCPSocket.new('1.1.1.1', 53); puts 'network allowed'\nrescue StandardError\n puts 'network blocked'\nend");

        assertThat(output.output().length()).isLessThanOrEqualTo(16_384);
        assertThat(output.output()).startsWith("x").endsWith("[output truncated]");
        assertThat(filesystem.output()).contains("write blocked");
        assertThat(network.output()).contains("network blocked");
    }

    @Test
    void killsLongRunningRubyWorkerAtTheContainerDeadline() {
        assertThatThrownBy(() -> provider.execute("ruby", "sleep 30"))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT));
    }

    private static boolean imageExists(String image) throws IOException, InterruptedException {
        Process process = new ProcessBuilder("docker", "image", "inspect", image)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        return process.waitFor() == 0;
    }
}
