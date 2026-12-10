package com.infotactsolutions.polyglotmesh.runtime;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/runtime")
public class RuntimeCapabilitiesController {
    private final RuntimeCapabilitiesService capabilitiesService;

    public RuntimeCapabilitiesController(RuntimeCapabilitiesService capabilitiesService) {
        this.capabilitiesService = capabilitiesService;
    }

    @GetMapping("/capabilities")
    public Mono<RuntimeCapabilities> capabilities() {
        return Mono.fromCallable(capabilitiesService::capabilities).subscribeOn(Schedulers.boundedElastic());
    }
}
