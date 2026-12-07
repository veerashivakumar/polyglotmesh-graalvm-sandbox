package com.infotactsolutions.polyglotmesh.api;

import java.time.Instant;
import java.util.Map;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebInputException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(ServerWebInputException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidRequest(ServerWebInputException exception) {
        if (hasCause(exception, DataBufferLimitException.class)) {
            return error(HttpStatus.PAYLOAD_TOO_LARGE, "Request body exceeds the allowed size.");
        }
        return error(HttpStatus.BAD_REQUEST, "Request body is missing or invalid.");
    }

    @ExceptionHandler(DataBufferLimitException.class)
    public ResponseEntity<Map<String, Object>> handleOversizedRequest(DataBufferLimitException exception) {
        return error(HttpStatus.PAYLOAD_TOO_LARGE, "Request body exceeds the allowed size.");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleRequestException(ResponseStatusException exception) {
        var status = HttpStatus.valueOf(exception.getStatusCode().value());
        return ResponseEntity.status(status).body(Map.of(
                "status", status.value(), "error", status.getReasonPhrase(),
                "message", exception.getReason() == null ? "Invalid request." : exception.getReason(),
                "timestamp", Instant.now()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpectedException(Exception exception) {
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Request could not be completed.");
    }

    private static ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of(
                "status", status.value(), "error", status.getReasonPhrase(),
                "message", message, "timestamp", Instant.now()));
    }

    private static boolean hasCause(Throwable exception, Class<? extends Throwable> causeType) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (causeType.isInstance(cause)) return true;
        }
        return false;
    }
}
