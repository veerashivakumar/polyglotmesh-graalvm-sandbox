package com.infotactsolutions.polyglotmesh.runtime;

import static org.springframework.test.web.reactive.server.WebTestClient.bindToController;
import static org.assertj.core.api.Assertions.assertThat;

import com.infotactsolutions.polyglotmesh.execution.ExecutionResponse;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class RuntimeCapabilitiesControllerTest {
    private final PolyglotRuntimeService runtimeService = new PolyglotRuntimeService();
    private final RuntimeCapabilitiesService capabilitiesService = new RuntimeCapabilitiesService(runtimeService,
            (language, source) -> new ExecutionResponse("00000000-0000-0000-0000-000000000001",
                    language, ExecutionResponse.Status.SUCCESS,
                    "javascript".equals(language) ? "2" : "1\n", null, 2));
    private final org.springframework.test.web.reactive.server.WebTestClient client = bindToController(
            new RuntimeCapabilitiesController(capabilitiesService)).build();

    @AfterEach
    void closeRuntime() {
        runtimeService.close();
    }

    @Test
    void returnsStructuredLiveRuntimeCapabilities() {
        client.get().uri("/api/runtime/capabilities").exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith("application/json")
                .expectBody()
                .jsonPath("$.runtimeName").isNotEmpty()
                .jsonPath("$.status").isEqualTo("INITIALIZED")
                .jsonPath("$.runtimeVersion").isNotEmpty()
                .jsonPath("$.hostJavaVersion").isNotEmpty()
                .jsonPath("$.languages").isArray()
                .jsonPath("$.languages[?(@.id == 'js')].status").isEqualTo("AVAILABLE")
                .jsonPath("$.languages[?(@.id == 'python')].status").isEqualTo("AVAILABLE")
                .jsonPath("$.languages[?(@.id == 'ruby')].status").isEqualTo("AVAILABLE");
    }

    @Test
    void doesNotReportLanguagesAvailableWhenTheExecutionWorkerFailsVerification() {
        var unavailable = new RuntimeCapabilitiesService(runtimeService, (language, source) -> {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "worker unavailable");
        });
        var capabilities = unavailable.capabilities();
        assertThat(capabilities.languages()).filteredOn(language -> language.id().equals("js"))
                .singleElement().satisfies(language -> {
                    assertThat(language.status()).isEqualTo(LanguageCapability.Status.INITIALIZATION_FAILED);
                    assertThat(language.diagnostic()).contains("worker unavailable");
                });
        assertThat(capabilities.languages()).filteredOn(language -> language.id().equals("python"))
                .singleElement().extracting(LanguageCapability::status)
                .isEqualTo(LanguageCapability.Status.INITIALIZATION_FAILED);
        assertThat(capabilities.languages()).filteredOn(language -> language.id().equals("ruby"))
                .singleElement().extracting(LanguageCapability::status)
                .isEqualTo(LanguageCapability.Status.INITIALIZATION_FAILED);
    }

    @Test
    void probesDockerWorkersEvenWhenTheEmbeddedRuntimeIsUnavailable() {
        var unavailableRuntime = new PolyglotRuntimeService(() -> {
            throw new IllegalStateException("embedded runtime unavailable");
        });
        var probedLanguages = new ConcurrentLinkedQueue<String>();
        var workerBacked = new RuntimeCapabilitiesService(unavailableRuntime, (language, source) -> {
            probedLanguages.add(language);
            return new ExecutionResponse("00000000-0000-0000-0000-000000000001",
                    language, ExecutionResponse.Status.SUCCESS, "javascript".equals(language) ? "2" : "1",
                    null, 2);
        });

        try {
            var capabilities = workerBacked.capabilities();
            assertThat(capabilities.status()).isEqualTo(RuntimeCapabilities.RuntimeStatus.UNAVAILABLE);
            assertThat(probedLanguages).containsExactlyInAnyOrder("javascript", "python", "ruby");
            assertThat(capabilities.languages()).allSatisfy(language ->
                    assertThat(language.status()).isEqualTo(LanguageCapability.Status.AVAILABLE));
        } finally {
            unavailableRuntime.close();
        }
    }
}
