package com.infotactsolutions.polyglotmesh.execution;

import com.mongodb.MongoException;
import java.util.List;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ScriptService {
    static final int MAX_NAME_CHARS = 80;
    private static final Pattern UUID_PATTERN = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Logger LOGGER = LoggerFactory.getLogger(ScriptService.class);
    private final ScriptRecordRepository repository;

    public ScriptService(ScriptRecordRepository repository) {
        this.repository = repository;
    }

    public List<ScriptRecord> list() {
        try {
            return repository.findAllByOrderByUpdatedAtDesc();
        } catch (Exception exception) {
            throw unavailable("list", exception);
        }
    }

    public ScriptRecord get(String id) {
        validateId(id);
        try {
            return repository.findById(id)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Saved script was not found."));
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (Exception exception) {
            throw unavailable("read", exception);
        }
    }

    public ScriptRecord create(ScriptController.ScriptRequest request) {
        validate(request);
        try {
            return repository.save(ScriptRecord.create(
                    request.name().trim(),
                    normalizeLanguage(request.language()),
                    request.sourceCode()
            ));
        } catch (Exception exception) {
            throw unavailable("save", exception);
        }
    }

    public ScriptRecord update(String id, ScriptController.ScriptRequest request) {
        validateId(id);
        validate(request);
        try {
            ScriptRecord existing = repository.findById(id)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Saved script was not found."));
            return repository.save(existing.updated(
                    request.name().trim(),
                    normalizeLanguage(request.language()),
                    request.sourceCode()
            ));
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (Exception exception) {
            throw unavailable("update", exception);
        }
    }

    public void delete(String id) {
        validateId(id);
        try {
            if (!repository.existsById(id)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Saved script was not found.");
            }
            repository.deleteById(id);
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (Exception exception) {
            throw unavailable("delete", exception);
        }
    }

    private static void validate(ScriptController.ScriptRequest request) {
        if (request == null
                || request.name() == null
                || request.name().isBlank()
                || request.name().trim().length() > MAX_NAME_CHARS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Script name must contain 1 to 80 characters.");
        }
        if (request.sourceCode() == null
                || request.sourceCode().isBlank()
                || request.sourceCode().length() > ExecutionService.MAX_SOURCE_CHARS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Script source must contain 1 to 20000 characters.");
        }
        if (!isSupportedLanguage(request.language())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Only JavaScript, Python, and Ruby scripts are supported.");
        }
    }

    private static boolean isSupportedLanguage(String language) {
        return "javascript".equals(language) || "js".equals(language)
                || "python".equals(language) || "ruby".equals(language);
    }

    private static String normalizeLanguage(String language) {
        return "js".equals(language) ? "javascript" : language;
    }

    private static void validateId(String id) {
        if (id == null || !UUID_PATTERN.matcher(id).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Script ID must be a UUID.");
        }
    }

    private static ResponseStatusException unavailable(String operation, Exception exception) {
        Throwable rootCause = exception;
        while (rootCause.getCause() != null && rootCause.getCause() != rootCause) {
            rootCause = rootCause.getCause();
        }
        if (rootCause instanceof MongoException mongoException) {
            LOGGER.error("Saved script {} failed; root cause type={}, MongoDB code={}.",
                    operation, rootCause.getClass().getName(), mongoException.getCode());
        } else {
            LOGGER.error("Saved script {} failed; root cause type={}.",
                    operation, rootCause.getClass().getName());
        }
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Saved script storage is unavailable.", exception);
    }
}
