package com.infotactsolutions.polyglotmesh.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.server.ResponseStatusException;

class ExecutionHistoryServiceTest {
    private static final String RECORD_ID = "00000000-0000-0000-0000-000000000001";
    private static final String MISSING_ID = "00000000-0000-0000-0000-000000000002";
    private final ExecutionRecordRepository repository = mock(ExecutionRecordRepository.class);
    private final ExecutionHistoryService service = new ExecutionHistoryService(repository);

    @Test void persistsSourceAndExecutionResult() {
        var response = new ExecutionResponse(RECORD_ID, "javascript", ExecutionResponse.Status.SUCCESS, "42", null, 12);
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        service.save(response, "console.log(42)");
        var saved = org.mockito.ArgumentCaptor.forClass(ExecutionRecord.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().sourceCode()).isEqualTo("console.log(42)");
        assertThat(saved.getValue().output()).isEqualTo("42");
        assertThat(saved.getValue().executedAt()).isNotNull();
    }

    @Test void persistsPythonExecutionResults() {
        var response = new ExecutionResponse(RECORD_ID, "python", ExecutionResponse.Status.SUCCESS, "42", null, 8);
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        service.save(response, "print(6 * 7)");
        var saved = org.mockito.ArgumentCaptor.forClass(ExecutionRecord.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().language()).isEqualTo("python");
        assertThat(saved.getValue().sourceCode()).isEqualTo("print(6 * 7)");
        assertThat(saved.getValue().output()).isEqualTo("42");
    }

    @Test void persistsRubyStandardErrorSeparatelyFromOutput() {
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var response = new ExecutionResponse(RECORD_ID, "ruby", ExecutionResponse.Status.SUCCESS,
                "visible output", null, "diagnostic output", 8);

        service.save(response, "puts 'visible output'; warn 'diagnostic output'");

        var saved = org.mockito.ArgumentCaptor.forClass(ExecutionRecord.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().output()).isEqualTo("visible output");
        assertThat(saved.getValue().stderr()).isEqualTo("diagnostic output");
    }

    @Test void doesNotHideMongoWriteFailure() {
        when(repository.save(any())).thenThrow(new IllegalStateException("mongo offline"));
        assertThatThrownBy(() -> service.save(new ExecutionResponse(RECORD_ID, "javascript", ExecutionResponse.Status.SUCCESS, "1", null, 1), "1"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("storage is unavailable")
                .hasCauseInstanceOf(IllegalStateException.class);
    }

    @Test void readsSortedPageWithPaginationMetadata() {
        var record = new ExecutionRecord(RECORD_ID, "javascript", ExecutionResponse.Status.ERROR, Instant.now(), 2, "", "failure", "throw 1");
        when(repository.findAll(PageRequest.of(1, 5, Sort.by(Sort.Direction.DESC, "executedAt"))))
                .thenReturn(new PageImpl<>(List.of(record), PageRequest.of(1, 5), 6));
        var result = service.list(1, 5);
        assertThat(result.items()).containsExactly(record);
        assertThat(result.totalElements()).isEqualTo(6);
        assertThat(result.totalPages()).isEqualTo(2);
    }

    @Test void rejectsInvalidPageSizeAndMapsStorageOutage() {
        assertThatThrownBy(() -> service.list(-1, 20)).isInstanceOf(ResponseStatusException.class);
        when(repository.findAll(any(PageRequest.class))).thenThrow(new IllegalStateException("mongo offline"));
        assertThatThrownBy(() -> service.list(0, 20))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception -> {
                    assertThat(exception.getStatusCode()).isEqualTo(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(exception).hasMessageContaining("storage is unavailable");
                });
    }

    @Test void mapsIndividualRecordReadFailureToUnavailable() {
        when(repository.findById(RECORD_ID)).thenThrow(new IllegalStateException("mongo offline"));
        assertThatThrownBy(() -> service.get(RECORD_ID)).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("storage is unavailable")
                .hasCauseInstanceOf(IllegalStateException.class);
    }

    @Test void getsAndDeletesIndividualRecords() {
        var record = new ExecutionRecord(RECORD_ID, "javascript", ExecutionResponse.Status.SUCCESS, Instant.now(), 3, "ok", null, "1");
        when(repository.findById(RECORD_ID)).thenReturn(Optional.of(record));
        when(repository.existsById(RECORD_ID)).thenReturn(true);
        assertThat(service.get(RECORD_ID)).isEqualTo(record);
        service.delete(RECORD_ID);
        verify(repository).deleteById(RECORD_ID);
        when(repository.findById(MISSING_ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get(MISSING_ID)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("not found");
        when(repository.existsById(MISSING_ID)).thenReturn(false);
        assertThatThrownBy(() -> service.delete(MISSING_ID)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("not found");
    }

    @Test void rejectsMalformedIdentifiersAndExcessivePageOffsets() {
        assertThatThrownBy(() -> service.get("not-a-uuid")).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Execution ID must be a UUID");
        assertThatThrownBy(() -> service.delete("")).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.list(ExecutionHistoryService.MAX_PAGE + 1, 20))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("Page must be between");
        verifyNoInteractions(repository);
    }

    @Test void rejectsInvalidPersistedRecordFields() {
        assertThatThrownBy(() -> new ExecutionRecord("not-a-uuid", "javascript", ExecutionResponse.Status.SUCCESS,
                Instant.now(), 1, "1", null, "1")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ExecutionRecord(RECORD_ID, "javascript", ExecutionResponse.Status.SUCCESS,
                Instant.now(), 1, "1", null, " ".repeat(ExecutionService.MAX_SOURCE_CHARS + 1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
