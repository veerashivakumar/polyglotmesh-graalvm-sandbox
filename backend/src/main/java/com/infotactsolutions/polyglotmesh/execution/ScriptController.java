package com.infotactsolutions.polyglotmesh.execution;

import java.util.List;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/scripts")
public class ScriptController {
    private final ScriptService scripts;

    public ScriptController(ScriptService scripts) {
        this.scripts = scripts;
    }

    @GetMapping
    public Mono<List<ScriptRecord>> list() {
        return Mono.fromCallable(scripts::list).subscribeOn(Schedulers.boundedElastic());
    }

    @GetMapping("/{id}")
    public Mono<ScriptRecord> get(@PathVariable String id) {
        return Mono.fromCallable(() -> scripts.get(id)).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<ScriptRecord> create(@RequestBody ScriptRequest request) {
        return Mono.fromCallable(() -> scripts.create(request)).subscribeOn(Schedulers.boundedElastic());
    }

    @PutMapping("/{id}")
    public Mono<ScriptRecord> update(@PathVariable String id, @RequestBody ScriptRequest request) {
        return Mono.fromCallable(() -> scripts.update(id, request)).subscribeOn(Schedulers.boundedElastic());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> delete(@PathVariable String id) {
        return Mono.fromRunnable(() -> scripts.delete(id)).subscribeOn(Schedulers.boundedElastic()).then();
    }

    public record ScriptRequest(String name, String language, String sourceCode) {}
}
