package com.infotactsolutions.polyglotmesh.execution;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BenchmarkServiceTest {
    @Test
    void returnsMeasuredComparisonForActiveDockerProvider() {
        ExecutionProvider provider = mock(ExecutionProvider.class);
        when(provider.inProcess()).thenReturn(false);
        when(provider.execute(anyString(), anyString())).thenReturn(
                new ExecutionResponse("bench", "javascript",
                        ExecutionResponse.Status.SUCCESS, "42", null, 1));

        BenchmarkService.BenchmarkReport report =
                new BenchmarkService(provider, 1).runComparison();

        assertThat(report.warmupIterations()).isEqualTo(2);
        assertThat(report.measuredIterations()).isEqualTo(10);
        assertThat(report.operation()).isEqualTo("21 * 2");
        assertThat(report.dockerWorker().status()).isEqualTo("AVAILABLE");
        assertThat(report.dockerWorker().coldGuestExecutionMs()).isEqualTo(1L);
        assertThat(report.inProcess().status()).isEqualTo("AVAILABLE");
        assertThat(report.traditionalRest().status()).isEqualTo("UNAVAILABLE");
    }
}
