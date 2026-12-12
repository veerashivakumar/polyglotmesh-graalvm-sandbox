package com.infotactsolutions.polyglotmesh.execution;

public record ExecutionResponse(String executionId, String language, Status status, String output, String error,
                                String stderr, long executionTimeMs) {
    public enum Status { SUCCESS, ERROR }

    public ExecutionResponse(String executionId, String language, Status status, String output, String error,
                             long executionTimeMs) {
        this(executionId, language, status, output, error, null, executionTimeMs);
    }
}
