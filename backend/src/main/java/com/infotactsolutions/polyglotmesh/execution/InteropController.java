package com.infotactsolutions.polyglotmesh.execution;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/interop")
public class InteropController {
    private final HashMapInteropService service;

    public InteropController(HashMapInteropService service) {
        this.service = service;
    }

    @GetMapping("/hashmap-python")
    public Mono<HashMapInteropService.Demonstration> demonstrate() {
        return Mono.fromCallable(service::demonstrate).subscribeOn(Schedulers.boundedElastic());
    }
}
