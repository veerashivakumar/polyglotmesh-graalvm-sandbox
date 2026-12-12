package com.infotactsolutions.polyglotmesh.execution;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ScriptServiceTest {
    @Test
    void createsAndNormalizesSavedScript() {
        ScriptRecordRepository repository = mock(ScriptRecordRepository.class);
        ScriptService service = new ScriptService(repository);
        ScriptController.ScriptRequest request =
                new ScriptController.ScriptRequest("  Pricing  ", "js", "console.log(42)");
        when(repository.save(org.mockito.ArgumentMatchers.any(ScriptRecord.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ScriptRecord saved = service.create(request);

        assertThat(saved.name()).isEqualTo("Pricing");
        assertThat(saved.language()).isEqualTo("javascript");
        assertThat(saved.sourceCode()).isEqualTo("console.log(42)");
        verify(repository).save(org.mockito.ArgumentMatchers.any(ScriptRecord.class));
    }

    @Test
    void rejectsUnsupportedLanguageAndBlankName() {
        ScriptService service = new ScriptService(mock(ScriptRecordRepository.class));

        assertThatThrownBy(() -> service.create(
                new ScriptController.ScriptRequest("", "python", "print('ok')")))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Script name");
        assertThatThrownBy(() -> service.create(
                new ScriptController.ScriptRequest("Test", "java", "System.out.println(1);")))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("JavaScript, Python, and Ruby");
    }

    @Test
    void listsSavedScriptsNewestFirst() {
        ScriptRecordRepository repository = mock(ScriptRecordRepository.class);
        ScriptRecord first = ScriptRecord.create("One", "python", "print(1)");
        when(repository.findAllByOrderByUpdatedAtDesc()).thenReturn(List.of(first));

        assertThat(new ScriptService(repository).list()).containsExactly(first);
    }

    @Test
    void deletesExistingScript() {
        ScriptRecordRepository repository = mock(ScriptRecordRepository.class);
        String id = UUID.randomUUID().toString();
        when(repository.existsById(id)).thenReturn(true);

        new ScriptService(repository).delete(id);

        verify(repository).deleteById(id);
    }
}
