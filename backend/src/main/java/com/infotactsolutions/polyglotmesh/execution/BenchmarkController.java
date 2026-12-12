package com.infotactsolutions.polyglotmesh.execution;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/benchmarks")
public class BenchmarkController {
    private final BenchmarkService benchmarks;

    public BenchmarkController(BenchmarkService benchmarks) {
        this.benchmarks = benchmarks;
    }

    @GetMapping("/baseline")
    public Mono<BenchmarkBaselineResponse> baseline() {
        return Mono.just(new BenchmarkBaselineResponse("traditional-http-mock", 42));
    }

    @GetMapping("/comparison")
    public Mono<BenchmarkService.BenchmarkReport> comparison() {
        return Mono.fromCallable(benchmarks::runComparison).subscribeOn(Schedulers.boundedElastic());
    }

    public record BenchmarkBaselineResponse(String service, int result) {}
}
