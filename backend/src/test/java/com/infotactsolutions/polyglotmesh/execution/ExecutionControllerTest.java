package com.infotactsolutions.polyglotmesh.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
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
}
