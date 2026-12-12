package com.infotactsolutions.polyglotmesh.execution;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/data-binding")
public class DataBindingController {
    private final DataBindingService service;

    public DataBindingController(DataBindingService service) {
        this.service = service;
    }

    @GetMapping("/datasets")
    public Mono<DatasetResponse> datasets() {
        return Mono.fromCallable(() -> new DatasetResponse(service.approvedDatasets()))
                .subscribeOn(Schedulers.boundedElastic());
    }

    @GetMapping("/execute")
    public Mono<DataBindingService.DataBindingResult> execute(
            @RequestParam(defaultValue = "standard-pricing") String dataset) {
        return Mono.fromCallable(() -> service.executeApprovedDataset(dataset))
                .subscribeOn(Schedulers.boundedElastic());
    }

    public record DatasetResponse(java.util.List<String> datasets) {}
}
