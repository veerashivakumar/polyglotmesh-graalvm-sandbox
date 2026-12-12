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
        String stderr,
        String sourceCode) {
    public ExecutionRecord(String executionId, String language, ExecutionResponse.Status status, Instant executedAt,
                           long executionTimeMs, String output, String error, String sourceCode) {
        this(executionId, language, status, executedAt, executionTimeMs, output, error, null, sourceCode);
    }

    public ExecutionRecord {
        if (executionId == null || !executionId.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")) {
            throw new IllegalArgumentException("Execution ID must be a UUID.");
        }
        if ((!"javascript".equals(language) && !"python".equals(language) && !"ruby".equals(language))
                || status == null || executedAt == null || executionTimeMs < 0) {
            throw new IllegalArgumentException("Execution history metadata is invalid.");
        }
        if (output == null || output.length() > ExecutionService.MAX_OUTPUT_BYTES + 64
                || (error != null && error.length() > 512)
                || (stderr != null && stderr.length() > ExecutionService.MAX_OUTPUT_BYTES + 64)) {
            throw new IllegalArgumentException("Execution history output exceeds its allowed size.");
        }
        if (sourceCode == null || sourceCode.isBlank() || sourceCode.length() > ExecutionService.MAX_SOURCE_CHARS) {
            throw new IllegalArgumentException("Execution history source is invalid.");
        }
    }

    static ExecutionRecord from(ExecutionResponse response, String sourceCode) {
        if (response == null) {
            throw new IllegalArgumentException("Execution response is required.");
        }
        return new ExecutionRecord(response.executionId(), response.language(), response.status(), Instant.now(),
                response.executionTimeMs(), response.output(), response.error(), response.stderr(), sourceCode);
    }
}
