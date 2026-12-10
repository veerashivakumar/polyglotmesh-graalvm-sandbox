package com.infotactsolutions.polyglotmesh.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.infotactsolutions.polyglotmesh.runtime.PolyglotRuntimeService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import com.fasterxml.jackson.databind.ObjectMapper;

class ExecutionServiceTest {
    private PolyglotRuntimeService runtime;
    private ExecutionService service;

    private InProcessExecutionProvider provider;
    @BeforeEach void setUp() { runtime = new PolyglotRuntimeService(); provider = new InProcessExecutionProvider(); service = new ExecutionService(provider, runtime); }
    @AfterEach void tearDown() { provider.close(); runtime.close(); }

    @Test void evaluatesJavaScriptAndCapturesConsoleOutputAndValue() {
        var result = service.execute("javascript", "const price = 100; console.log(price * 2); price + 1");
        assertThat(result.status()).isEqualTo(ExecutionResponse.Status.SUCCESS);
        assertThat(result.output()).contains("200", "101");
        assertThat(result.executionTimeMs()).isGreaterThanOrEqualTo(0);
    }

    @Test void reportsGuestSyntaxAndRuntimeErrorsWithoutStackTrace() {
        var syntax = service.execute("javascript", "const = ;");
        assertThat(syntax.status()).isEqualTo(ExecutionResponse.Status.ERROR);
        assertThat(syntax.error()).contains("syntax error").doesNotContain("\tat ");
        var runtimeError = service.execute("javascript", "throw new Error('guest failure')");
        assertThat(runtimeError.status()).isEqualTo(ExecutionResponse.Status.ERROR);
        assertThat(runtimeError.error()).contains("guest failure").doesNotContain("\tat ");
    }

    @Test void rejectsBlankOversizedAndUnsupportedRequests() {
        assertThatThrownBy(() -> service.execute("javascript", " ")).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.execute("javascript", null)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.execute("javascript", "x".repeat(ExecutionService.MAX_SOURCE_CHARS + 1)))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.execute(null, "1")).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.execute("java", "System.out.println(1)"))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.execute("ruby", "puts 'no'")).isInstanceOf(ResponseStatusException.class);
    }

    @Test void inProcessProviderRejectsPythonBecauseItIsNotInstalledInTheHostEngine() {
        assertThatThrownBy(() -> service.execute("python", "print(1)"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("python runtime is unavailable");
    }

    @Test void sendsPythonToTheIsolatedProviderAndReturnsItsExecutionResponse() {
        var expected = new ExecutionResponse("00000000-0000-0000-0000-000000000003", "python",
                ExecutionResponse.Status.SUCCESS, "42\n", null, 3);
        ExecutionProvider pythonProvider = (language, code) -> {
            assertThat(language).isEqualTo("python");
            assertThat(code).isEqualTo("print(6 * 7)");
            return expected;
        };
        var dockerService = new ExecutionService(pythonProvider, runtime);

        assertThat(dockerService.execute("python", "print(6 * 7)")).isEqualTo(expected);
    }

    @Test void deniesHostClassesAndKeepsSeparateContextState() {
        var restricted = service.execute("javascript", "Java.type('java.lang.System')");
        assertThat(restricted.status()).isEqualTo(ExecutionResponse.Status.ERROR);
        assertThat(service.execute("javascript", "typeof privateValue").output()).isEqualTo("undefined");
        assertThat(service.execute("javascript", "var privateValue = 1; privateValue").output()).isEqualTo("1");
        assertThat(service.execute("javascript", "typeof privateValue").output()).isEqualTo("undefined");
    }

    @Test void deniesFilesystemAndNetworkAccess() {
        assertThat(service.execute("javascript", "Java.type('java.nio.file.Files').readString(Java.type('java.nio.file.Path').of('README.md'))").status())
                .isEqualTo(ExecutionResponse.Status.ERROR);
        assertThat(service.execute("javascript", "Java.type('java.net.Socket').new('example.com', 80)").status())
                .isEqualTo(ExecutionResponse.Status.ERROR);
    }

    @Test void boundsCapturedOutput() {
        var response = service.execute("javascript", "console.log('x'.repeat(20000))");
        assertThat(response.output().length()).isLessThan(ExecutionService.MAX_OUTPUT_BYTES + 100);
        assertThat(response.output()).contains("output truncated");
    }

    @Test void cancelsLongRunningGuestEvaluation() {
        var response = service.execute("javascript", "while (true) { }");
        assertThat(response.status()).isEqualTo(ExecutionResponse.Status.ERROR);
        assertThat(response.error()).containsAnyOf("time limit", "statement limit");
    }

    @Test void dockerUnavailableFailsClosedWithoutInProcessFallback() {
        var unavailable = new ContainerExecutionProvider(new ObjectMapper(), args -> { throw new ContainerExecutionProvider.UnavailableException(); });
        var isolatedService = new ExecutionService(unavailable, runtime);
        assertThatThrownBy(() -> isolatedService.execute("javascript", "1 + 1"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Isolated execution worker is unavailable");
    }

    @Test void storesGuestExecutionResultsIncludingGuestErrorsBeforeReturning() {
        var history = mock(ExecutionHistoryService.class);
        var response = new ExecutionResponse("00000000-0000-0000-0000-000000000001", "javascript", ExecutionResponse.Status.ERROR, "partial", "guest failure", 4);
        ExecutionProvider scriptedProvider = (language, code) -> response;
        var persisted = new ExecutionService(scriptedProvider, runtime, history);
        assertThat(persisted.execute("javascript", "throw new Error('guest failure')")).isEqualTo(response);
        verify(history).save(response, "throw new Error('guest failure')");
    }

    @Test void reportsPersistenceFailureInsteadOfReturningUnsavedExecutionSuccess() {
        var history = mock(ExecutionHistoryService.class);
        doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "storage unavailable"))
                .when(history).save(any(), anyString());
        ExecutionProvider scriptedProvider = (language, code) -> new ExecutionResponse("00000000-0000-0000-0000-000000000002", language, ExecutionResponse.Status.SUCCESS, "1", null, 1);
        var persisted = new ExecutionService(scriptedProvider, runtime, history);
        assertThatThrownBy(() -> persisted.execute("javascript", "1"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("storage unavailable");
    }
}
