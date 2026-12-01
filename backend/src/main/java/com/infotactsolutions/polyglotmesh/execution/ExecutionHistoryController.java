package com.infotactsolutions.polyglotmesh.execution;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/executions")
public class ExecutionHistoryController {
    private final ExecutionHistoryService history;
    public ExecutionHistoryController(ExecutionHistoryService history) { this.history = history; }

    @GetMapping
    public Mono<ExecutionHistoryService.HistoryPage> list(@RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "20") int size) {
        return Mono.fromCallable(() -> history.list(page, size)).subscribeOn(Schedulers.boundedElastic());
    }

    @GetMapping("/{id}")
    public Mono<ExecutionRecord> get(@PathVariable String id) {
        return Mono.fromCallable(() -> history.get(id)).subscribeOn(Schedulers.boundedElastic());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> delete(@PathVariable String id) {
        return Mono.fromRunnable(() -> history.delete(id)).subscribeOn(Schedulers.boundedElastic()).then();
    }
}
