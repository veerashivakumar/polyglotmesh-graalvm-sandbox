package com.infotactsolutions.polyglotmesh.execution;

import java.util.List;
import java.util.regex.Pattern;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ExecutionHistoryService {
    static final int MAX_PAGE = 10_000;
    private static final Pattern EXECUTION_ID = Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private final ExecutionRecordRepository repository;

    public ExecutionHistoryService(ExecutionRecordRepository repository) { this.repository = repository; }

    public void save(ExecutionResponse response, String sourceCode) {
        try { repository.save(ExecutionRecord.from(response, sourceCode)); }
        catch (Exception exception) { throw unavailable(); }
    }

    public HistoryPage list(int page, int size) {
        if (page < 0 || page > MAX_PAGE || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be between 0 and 10000 and size must be between 1 and 100.");
        }
        try {
            var result = repository.findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "executedAt")));
            return new HistoryPage(result.getContent(), page, size, result.getTotalElements(), result.getTotalPages());
        } catch (Exception exception) { throw unavailable(); }
    }

    public ExecutionRecord get(String id) {
        validateId(id);
        try { return repository.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Execution record was not found.")); }
        catch (ResponseStatusException exception) { throw exception; }
        catch (Exception exception) { throw unavailable(); }
    }

    public void delete(String id) {
        validateId(id);
        try {
            if (!repository.existsById(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Execution record was not found.");
            repository.deleteById(id);
        } catch (ResponseStatusException exception) { throw exception; }
        catch (Exception exception) { throw unavailable(); }
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Execution history storage is unavailable; the execution result was not confirmed as saved.");
    }

    private static void validateId(String id) {
        if (id == null || !EXECUTION_ID.matcher(id).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Execution ID must be a UUID.");
        }
    }

    public record HistoryPage(List<ExecutionRecord> items, int page, int size, long totalElements, int totalPages) { }
}
