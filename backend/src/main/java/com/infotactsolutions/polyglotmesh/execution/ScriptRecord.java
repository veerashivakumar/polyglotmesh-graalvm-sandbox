package com.infotactsolutions.polyglotmesh.execution;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("scripts")
public record ScriptRecord(
        @Id String id,
        String name,
        String language,
        String sourceCode,
        Instant createdAt,
        Instant updatedAt
) {
    public static ScriptRecord create(String name, String language, String sourceCode) {
        Instant now = Instant.now();
        return new ScriptRecord(UUID.randomUUID().toString(), name, language, sourceCode, now, now);
    }

    public ScriptRecord updated(String name, String language, String sourceCode) {
        return new ScriptRecord(id, name, language, sourceCode, createdAt, Instant.now());
    }
}
