package com.infotactsolutions.polyglotmesh.execution;

import java.util.List;
import java.util.regex.Pattern;
import com.mongodb.MongoException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ExecutionHistoryService {
    static final int MAX_PAGE = 10_000;
    private static final Pattern EXECUTION_ID = Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Logger LOGGER = LoggerFactory.getLogger(ExecutionHistoryService.class);
    private final ExecutionRecordRepository repository;

    public ExecutionHistoryService(ExecutionRecordRepository repository) { this.repository = repository; }

    public void save(ExecutionResponse response, String sourceCode) {
        var record = ExecutionRecord.from(response, sourceCode);
        try { repository.save(record); }
        catch (Exception exception) { throw unavailable("save", exception); }
    }

    public HistoryPage list(int page, int size) {
        if (page < 0 || page > MAX_PAGE || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be between 0 and 10000 and size must be between 1 and 100.");
        }
        try {
            var result = repository.findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "executedAt")));
            return new HistoryPage(result.getContent(), page, size, result.getTotalElements(), result.getTotalPages());
        } catch (Exception exception) { throw unavailable("list", exception); }
    }

    public ExecutionRecord get(String id) {
        validateId(id);
        try { return repository.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Execution record was not found.")); }
        catch (ResponseStatusException exception) { throw exception; }
        catch (Exception exception) { throw unavailable("read", exception); }
    }

    public void delete(String id) {
        validateId(id);
        try {
            if (!repository.existsById(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Execution record was not found.");
            repository.deleteById(id);
        } catch (ResponseStatusException exception) { throw exception; }
        catch (Exception exception) { throw unavailable("delete", exception); }
    }

    private static ResponseStatusException unavailable(String operation, Exception exception) {
        Throwable rootCause = exception;
        while (rootCause.getCause() != null && rootCause.getCause() != rootCause) {
            rootCause = rootCause.getCause();
        }
        if (rootCause instanceof MongoException mongoException) {
            LOGGER.error("Execution history {} failed; root cause type={}, MongoDB code={}.",
                    operation, rootCause.getClass().getName(), mongoException.getCode());
        } else {
            LOGGER.error("Execution history {} failed; root cause type={}.",
                    operation, rootCause.getClass().getName());
        }
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Execution history storage is unavailable; the execution result was not confirmed as saved.", exception);
    }

    private static void validateId(String id) {
        if (id == null || !EXECUTION_ID.matcher(id).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Execution ID must be a UUID.");
        }
    }

    public record HistoryPage(List<ExecutionRecord> items, int page, int size, long totalElements, int totalPages) { }
}
