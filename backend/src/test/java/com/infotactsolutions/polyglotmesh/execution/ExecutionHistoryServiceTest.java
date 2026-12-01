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
    private final ExecutionRecordRepository repository = mock(ExecutionRecordRepository.class);
    private final ExecutionHistoryService service = new ExecutionHistoryService(repository);

    @Test void persistsSourceAndExecutionResult() {
        var response = new ExecutionResponse("id-1", "javascript", ExecutionResponse.Status.SUCCESS, "42", null, 12);
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        service.save(response, "console.log(42)");
        var saved = org.mockito.ArgumentCaptor.forClass(ExecutionRecord.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().sourceCode()).isEqualTo("console.log(42)");
        assertThat(saved.getValue().output()).isEqualTo("42");
        assertThat(saved.getValue().executedAt()).isNotNull();
    }

    @Test void doesNotHideMongoWriteFailure() {
        when(repository.save(any())).thenThrow(new IllegalStateException("mongo offline"));
        assertThatThrownBy(() -> service.save(new ExecutionResponse("id", "javascript", ExecutionResponse.Status.SUCCESS, "1", null, 1), "1"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("storage is unavailable");
    }

    @Test void readsSortedPageWithPaginationMetadata() {
        var record = new ExecutionRecord("id", "javascript", ExecutionResponse.Status.ERROR, Instant.now(), 2, "", "failure", "throw 1");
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
        assertThatThrownBy(() -> service.list(0, 20)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("storage is unavailable");
    }

    @Test void getsAndDeletesIndividualRecords() {
        var record = new ExecutionRecord("id", "javascript", ExecutionResponse.Status.SUCCESS, Instant.now(), 3, "ok", null, "1");
        when(repository.findById("id")).thenReturn(Optional.of(record));
        when(repository.existsById("id")).thenReturn(true);
        assertThat(service.get("id")).isEqualTo(record);
        service.delete("id");
        verify(repository).deleteById("id");
        when(repository.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get("missing")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("not found");
        when(repository.existsById("missing")).thenReturn(false);
        assertThatThrownBy(() -> service.delete("missing")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("not found");
    }
}
