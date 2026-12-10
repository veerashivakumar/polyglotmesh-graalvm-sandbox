package com.infotactsolutions.polyglotmesh.execution;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.DoubleSummaryStatistics;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ContainerExecutionBenchmarkTest {
    @Test
    void measuresRepeatedDockerWorkerExecutionsWhenTheLivePrerequisitesExist() {
        var provider = new ContainerExecutionProvider(new ObjectMapper(), "polyglotmesh-js-worker:day5");
        var durations = new ArrayList<Long>();
        int successes = 0;
        int failures = 0;

        for (int index = 0; index < 10; index++) {
            long started = System.nanoTime();
            try {
                var response = provider.execute("javascript", "(10 * " + (index + 1) + ") + 1");
                if (response.status() == ExecutionResponse.Status.SUCCESS) {
                    successes++;
                } else {
                    failures++;
                }
            } catch (ResponseStatusException exception) {
                failures++;
            } finally {
                durations.add((System.nanoTime() - started) / 1_000_000);
            }
        }

        assumeTrue(successes > 0, "Docker worker benchmark skipped: no successful live executions.");
        durations.sort(Long::compareTo);
        var statistics = new DoubleSummaryStatistics();
        durations.forEach(value -> statistics.accept(value));
        double median = durations.size() % 2 == 0
                ? (durations.get(durations.size() / 2 - 1) + durations.get(durations.size() / 2)) / 2.0
                : durations.get(durations.size() / 2);

        System.out.printf(
                "Docker benchmark: executions=10 successes=%d failures=%d minMs=%.0f medianMs=%.1f maxMs=%.0f meanMs=%.1f%n",
                successes, failures, statistics.getMin(), median, statistics.getMax(), statistics.getAverage());

        org.assertj.core.api.Assertions.assertThat(successes).isEqualTo(10);
        org.assertj.core.api.Assertions.assertThat(failures).isZero();
    }
}
