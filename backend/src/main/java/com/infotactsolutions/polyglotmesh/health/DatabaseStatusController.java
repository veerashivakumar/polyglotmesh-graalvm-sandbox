package com.infotactsolutions.polyglotmesh.health;

import java.time.Instant;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/database")
public class DatabaseStatusController {
    private final MongoTemplate mongoTemplate;
    public DatabaseStatusController(MongoTemplate mongoTemplate) { this.mongoTemplate = mongoTemplate; }

    @GetMapping("/status")
    public Mono<DatabaseStatus> status() {
        return Mono.fromCallable(() -> {
            try {
                mongoTemplate.getDb().runCommand(new org.bson.Document("ping", 1));
                return new DatabaseStatus("CONNECTED", mongoTemplate.getDb().getName(), null, Instant.now(), null);
            } catch (Exception exception) {
                return new DatabaseStatus("DISCONNECTED", null, false, Instant.now(), "MongoDB could not be reached.");
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    public record DatabaseStatus(String status, String database, Boolean historyPersistenceEnabled, Instant checkedAt, String error) { }
}
