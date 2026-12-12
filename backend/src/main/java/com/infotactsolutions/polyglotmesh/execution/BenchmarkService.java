package com.infotactsolutions.polyglotmesh.execution;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class BenchmarkService {
    private static final int WARMUP_ITERATIONS = 2;
    private static final int MEASURED_ITERATIONS = 10;
    private final ExecutionProvider activeProvider;
    private final int serverPort;

    public BenchmarkService(ExecutionProvider activeProvider,
                            @Value("${server.port:8080}") int serverPort) {
        this.activeProvider = activeProvider;
        this.serverPort = serverPort;
    }

    public BenchmarkReport runComparison() {
        Samples inProcess = measureInProcess();

        Samples docker = activeProvider.inProcess()
                ? Samples.unavailable("Docker benchmark not run: active provider is in-process.")
                : measureProvider("docker-worker", activeProvider);

        Samples rest = measureRestBaseline();
        return new BenchmarkReport(
                WARMUP_ITERATIONS,
                MEASURED_ITERATIONS,
                "21 * 2",
                inProcess,
                docker,
                rest,
                "Guest execution time is the worker/provider-reported duration. Total samples include HTTP or process overhead where stated."
        );
    }

    private Samples measureInProcess() {
        try (InProcessExecutionProvider provider = new InProcessExecutionProvider()) {
            for (int i = 0; i < WARMUP_ITERATIONS; i++) {
                provider.execute("javascript", "21 * 2");
            }
            List<Double> total = new ArrayList<>();
            List<Double> guest = new ArrayList<>();
            long coldStart = System.nanoTime();
            ExecutionResponse cold = provider.execute("javascript", "21 * 2");
            coldStart = (System.nanoTime() - coldStart) / 1_000_000L;
            for (int i = 0; i < MEASURED_ITERATIONS; i++) {
                long started = System.nanoTime();
                ExecutionResponse response = provider.execute("javascript", "21 * 2");
                double elapsed = (System.nanoTime() - started) / 1_000_000.0;
                total.add(elapsed);
                guest.add((double) response.executionTimeMs());
            }
            return Samples.available(total, guest, (double) coldStart, cold.executionTimeMs());
        } catch (RuntimeException exception) {
            return Samples.unavailable("In-process benchmark unavailable: " + exception.getClass().getSimpleName());
        }
    }

    private Samples measureProvider(String name, ExecutionProvider provider) {
        try {
            for (int i = 0; i < WARMUP_ITERATIONS; i++) {
                provider.execute("javascript", "21 * 2");
            }
            List<Double> total = new ArrayList<>();
            List<Double> guest = new ArrayList<>();
            long coldStart = System.nanoTime();
            ExecutionResponse cold = provider.execute("javascript", "21 * 2");
            coldStart = (System.nanoTime() - coldStart) / 1_000_000L;
            for (int i = 0; i < MEASURED_ITERATIONS; i++) {
                long started = System.nanoTime();
                ExecutionResponse response = provider.execute("javascript", "21 * 2");
                total.add((System.nanoTime() - started) / 1_000_000.0);
                guest.add((double) response.executionTimeMs());
            }
            return Samples.available(total, guest, (double) coldStart, cold.executionTimeMs());
        } catch (RuntimeException exception) {
            return Samples.unavailable(name + " benchmark unavailable: " + exception.getClass().getSimpleName());
        }
    }

    private Samples measureRestBaseline() {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        URI uri = URI.create("http://127.0.0.1:" + serverPort + "/api/benchmarks/baseline");
        List<Double> total = new ArrayList<>();
        try {
            for (int i = 0; i < WARMUP_ITERATIONS; i++) {
                client.send(HttpRequest.newBuilder(uri).GET().timeout(Duration.ofSeconds(2)).build(),
                        HttpResponse.BodyHandlers.discarding());
            }
            long coldStart = System.nanoTime();
            client.send(HttpRequest.newBuilder(uri).GET().timeout(Duration.ofSeconds(2)).build(),
                    HttpResponse.BodyHandlers.discarding());
            double cold = (System.nanoTime() - coldStart) / 1_000_000.0;
            for (int i = 0; i < MEASURED_ITERATIONS; i++) {
                long started = System.nanoTime();
                client.send(HttpRequest.newBuilder(uri).GET().timeout(Duration.ofSeconds(2)).build(),
                        HttpResponse.BodyHandlers.discarding());
                total.add((System.nanoTime() - started) / 1_000_000.0);
            }
            return Samples.available(total, List.of(), cold, null);
        } catch (Exception exception) {
            return Samples.unavailable("Traditional loopback HTTP baseline unavailable: "
                    + exception.getClass().getSimpleName());
        }
    }

    public record BenchmarkReport(int warmupIterations, int measuredIterations, String operation,
                                  Samples inProcess, Samples dockerWorker, Samples traditionalRest,
                                  String methodology) {}

    public record Samples(String status, String diagnostic, Metrics totalRequest,
                          Metrics guestExecution, Double coldStartMs, Long coldGuestExecutionMs) {
        static Samples available(List<Double> total, List<Double> guest, double coldStart, Long coldGuest) {
            return new Samples("AVAILABLE", null, metrics(total),
                    guest.isEmpty() ? null : metrics(guest),
                    coldStart, coldGuest);
        }
        static Samples unavailable(String diagnostic) {
            return new Samples("UNAVAILABLE", diagnostic, null, null, null, null);
        }
    }

    public record Metrics(double medianMs, double p95Ms, double minMs, double maxMs, double meanMs) {}

    private static Metrics metrics(List<Double> values) {
        if (values.isEmpty()) return null;
        List<Double> sorted = values.stream().sorted(Comparator.naturalOrder()).toList();
        double median = sorted.size() % 2 == 0
                ? (sorted.get(sorted.size() / 2 - 1) + sorted.get(sorted.size() / 2)) / 2.0
                : sorted.get(sorted.size() / 2);
        int p95Index = (int) Math.ceil(sorted.size() * 0.95) - 1;
        double mean = sorted.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        return new Metrics(median, sorted.get(Math.max(0, p95Index)), sorted.get(0),
                sorted.get(sorted.size() - 1), mean);
    }
}
