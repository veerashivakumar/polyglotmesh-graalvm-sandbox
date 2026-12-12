package com.infotactsolutions.polyglotmesh.runtime;

import com.infotactsolutions.polyglotmesh.execution.ExecutionProvider;
import com.infotactsolutions.polyglotmesh.execution.ExecutionResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RuntimeCapabilitiesService {
    private static final Logger log = LoggerFactory.getLogger(RuntimeCapabilitiesService.class);
    private final PolyglotRuntimeService runtimeService;
    private final ExecutionProvider executionProvider;

    public RuntimeCapabilitiesService(PolyglotRuntimeService runtimeService, ExecutionProvider executionProvider) {
        this.runtimeService = runtimeService;
        this.executionProvider = executionProvider;
    }

    public RuntimeCapabilities capabilities() {
        RuntimeCapabilities snapshot = runtimeService.capabilities();
        var candidates = executionProvider.inProcess()
                ? snapshot.languages().stream()
                : snapshot.languages().parallelStream();
        var languages = candidates
                .map(language -> executionProvider.inProcess()
                        && (snapshot.status() != RuntimeCapabilities.RuntimeStatus.INITIALIZED
                        || language.status() != LanguageCapability.Status.AVAILABLE)
                        ? language
                        : verifyLanguage(language))
                .toList();
        return new RuntimeCapabilities(snapshot.runtimeName(), snapshot.status(), snapshot.runtimeVersion(),
                snapshot.hostJavaVersion(), executionProvider.inProcess() ? "in-process" : "docker",
                languages, snapshot.diagnostic());
    }

    private LanguageCapability verifyLanguage(LanguageCapability language) {
        if (!"js".equals(language.id()) && !"python".equals(language.id()) && !"ruby".equals(language.id())) {
            return language;
        }
        String executionLanguage;
        String source;
        String expectedOutput;
        switch (language.id()) {
            case "js" -> {
                executionLanguage = "javascript";
                source = "1 + 1";
                expectedOutput = "2";
            }
            case "python" -> {
                executionLanguage = "python";
                source = "print(1)";
                expectedOutput = "1";
            }
            case "ruby" -> {
                executionLanguage = "ruby";
                source = "puts 1";
                expectedOutput = "1";
            }
            default -> {
                return new LanguageCapability(language.id(), language.displayName(),
                        LanguageCapability.Status.NOT_INSTALLED, "Execution is not implemented.");
            }
        }

        try {
            ExecutionResponse result = executionProvider.execute(executionLanguage, source);
            if (result.status() == ExecutionResponse.Status.SUCCESS
                    && expectedOutput.equals(result.output().trim())) {
                return new LanguageCapability(language.id(), language.displayName(),
                        LanguageCapability.Status.AVAILABLE, null);
            }
            log.warn("Runtime verification returned an unexpected result for {}", language.id());
            return failed(language, "Worker verification did not return the expected output.");
        } catch (ResponseStatusException exception) {
            log.warn("Runtime verification failed for {}: {}", language.id(), exception.getReason());
            return failed(language, "Execution worker verification failed; " + exception.getReason());
        } catch (RuntimeException exception) {
            log.warn("Runtime verification failed for {}", language.id(), exception);
            return failed(language, "Execution worker verification failed; check server logs for details.");
        }
    }

    private static LanguageCapability failed(LanguageCapability language, String diagnostic) {
        return new LanguageCapability(language.id(), language.displayName(),
                LanguageCapability.Status.INITIALIZATION_FAILED, diagnostic);
    }
}
