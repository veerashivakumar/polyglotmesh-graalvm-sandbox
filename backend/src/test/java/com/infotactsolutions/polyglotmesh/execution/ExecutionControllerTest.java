package com.infotactsolutions.polyglotmesh.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.infotactsolutions.polyglotmesh.api.ApiExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.server.ResponseStatusException;

class ExecutionControllerTest {
    private final ExecutionService service = mock(ExecutionService.class);
    private final ExecutionController controller = new ExecutionController(service);

    @Test
    void rejectsNullJsonRequestAsBadRequest() {
        assertThatThrownBy(() -> controller.execute(null).block())
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(service);
    }

    @Test
    void returnsServiceUnavailableWhenHistoryPersistenceFails() {
        when(service.execute(anyString(), anyString())).thenThrow(new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "Execution history storage is unavailable; the execution result was not confirmed as saved."));
        WebTestClient client = WebTestClient.bindToController(controller)
                .controllerAdvice(new ApiExceptionHandler()).build();

        client.post().uri("/api/executions").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"language\":\"javascript\",\"code\":\"1 + 1\"}")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
                .expectBody()
                .jsonPath("$.status").isEqualTo(503)
                .jsonPath("$.message").isEqualTo("Execution history storage is unavailable; the execution result was not confirmed as saved.");
    }
}
