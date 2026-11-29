package com.codesnipvault.svt.unit;

import com.codesnipvault.svt.support.DatabaseGateway;
import com.codesnipvault.svt.support.SnippetManager;
import com.codesnipvault.svt.support.StatementGateway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.junit.jupiter.MockitoExtension;

import java.sql.SQLException;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SnippetUnitTest {

    // =========================================================================
    // 1. Black-Box EP / BVA: SnippetManager.create() and update() validation
    // =========================================================================

    @ParameterizedTest(name = "[{index}] title={0}, code={1}, language={2}")
    @MethodSource("missingRequiredSnippetFieldsProvider")
    void testCreateRejectsMissingRequiredFields(String title, String code, String language) throws SQLException {
        DatabaseGateway db = mock(DatabaseGateway.class);

        SnippetManager snippet = new SnippetManager(db);
        Object result = snippet.create(1, title, "Optional description", code, language, "php");

        verify(db, never()).beginTransaction();
        assertEquals("Title, language, and code are required.", result);
    }

    @ParameterizedTest(name = "[{index}] title={0}, code={1}, language={2}")
    @MethodSource("missingRequiredSnippetFieldsProvider")
    void testUpdateRejectsMissingRequiredFields(String title, String code, String language) throws SQLException {
        DatabaseGateway db = mock(DatabaseGateway.class);

        SnippetManager snippet = new SnippetManager(db);
        Object result = snippet.update(10, 1, title, "Optional description", code, language, "php");

        verify(db, never()).beginTransaction();
        assertEquals("Title, language, and code are required.", result);
    }

    static Stream<Arguments> missingRequiredSnippetFieldsProvider() {
        return Stream.of(
                Arguments.of("", "echo 1;", "php"),
                Arguments.of("Hello World", "", "php"),
                Arguments.of("Hello World", "echo 1;", ""),
                Arguments.of("", "", "")
        );
    }

    // =========================================================================
    // 2. Mockito Mock Tests: SnippetManager.delete() & getUserLanguages()
    // =========================================================================

    @Test
    void testDeleteExecutesWithSnippetIdAndOwnerId() throws SQLException {
        StatementGateway stmt = mock(StatementGateway.class);
        when(stmt.execute(5, 1)).thenReturn(true);

        DatabaseGateway db = mock(DatabaseGateway.class);
        when(db.prepare("DELETE FROM snippets WHERE id = ? AND user_id = ?")).thenReturn(stmt);

        SnippetManager snippet = new SnippetManager(db);
        assertTrue(snippet.delete(5, 1));

        verify(db, times(1)).prepare("DELETE FROM snippets WHERE id = ? AND user_id = ?");
        verify(stmt, times(1)).execute(5, 1);
    }

    @Test
    void testGetUserLanguagesFetchesColumnListForUser() throws SQLException {
        StatementGateway stmt = mock(StatementGateway.class);
        when(stmt.execute(7)).thenReturn(true);
        when(stmt.fetchColumnList()).thenReturn(List.of("javascript", "php", "sql"));

        DatabaseGateway db = mock(DatabaseGateway.class);
        when(db.prepare(argThat(sql -> sql != null && sql.contains("SELECT DISTINCT language FROM snippets"))))
                .thenReturn(stmt);

        SnippetManager snippet = new SnippetManager(db);
        assertEquals(List.of("javascript", "php", "sql"), snippet.getUserLanguages(7));

        verify(stmt, times(1)).execute(7);
        verify(stmt, times(1)).fetchColumnList();
    }

    // =========================================================================
    // 3. Error Handling (Mocked DB Exceptions & Transaction Rollback)
    // =========================================================================

    @Test
    void testCreateRollsBackTransactionAndReturnsFriendlyErrorOnDatabaseException() throws SQLException {
        DatabaseGateway db = mock(DatabaseGateway.class);
        when(db.prepare(anyString())).thenThrow(new SQLException("Simulated DB insert failure"));

        SnippetManager snippet = new SnippetManager(db);
        String result = String.valueOf(snippet.create(1, "Valid Title", "Desc", "echo \"hi\";", "php", "demo"));

        verify(db, times(1)).beginTransaction();
        verify(db, times(1)).prepare(anyString());
        verify(db, times(1)).rollBack();
        verify(db, never()).commit();
        assertTrue(result.startsWith("Failed to save snippet:"));
        assertTrue(result.contains("Simulated DB insert failure"));
    }

    @Test
    void testUpdateRollsBackTransactionAndReturnsFriendlyErrorOnDatabaseException() throws SQLException {
        DatabaseGateway db = mock(DatabaseGateway.class);
        when(db.prepare(anyString())).thenThrow(new SQLException("Simulated DB update failure"));

        SnippetManager snippet = new SnippetManager(db);
        String result = String.valueOf(snippet.update(5, 1, "Valid Title", "Desc", "echo \"hi\";", "php", "demo"));

        verify(db, times(1)).beginTransaction();
        verify(db, times(1)).prepare(anyString());
        verify(db, times(1)).rollBack();
        verify(db, never()).commit();
        assertTrue(result.startsWith("Failed to update snippet:"));
        assertTrue(result.contains("Simulated DB update failure"));
    }
}

