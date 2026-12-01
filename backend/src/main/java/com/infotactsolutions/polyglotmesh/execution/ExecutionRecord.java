package com.infotactsolutions.polyglotmesh.execution;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("executions")
public record ExecutionRecord(
        @Id String executionId,
        String language,
        ExecutionResponse.Status status,
        @Indexed Instant executedAt,
        long executionTimeMs,
        String output,
        String error,
        String sourceCode) {
    static ExecutionRecord from(ExecutionResponse response, String sourceCode) {
        return new ExecutionRecord(response.executionId(), response.language(), response.status(), Instant.now(),
                response.executionTimeMs(), response.output(), response.error(), sourceCode);
    }
}
