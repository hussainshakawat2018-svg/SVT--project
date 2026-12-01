package com.codesnipvault.svt.integration;

import com.codesnipvault.svt.support.DatabaseGateway;
import com.codesnipvault.svt.support.JdbcDatabaseGateway;
import com.codesnipvault.svt.support.SnippetManager;
import com.codesnipvault.svt.support.TestConfig;
import com.codesnipvault.svt.support.UserManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SnippetIntegrationTest {

    private Connection connection;
    private DatabaseGateway db;
    private UserManager userModel;
    private SnippetManager snippetModel;
    private int userAId;
    private int userBId;

    @BeforeEach
    void setUp() throws SQLException {
        connection = TestConfig.getTestConnection();
        TestConfig.resetTestDatabase(connection);
        db = new JdbcDatabaseGateway(connection);
        userModel = new UserManager(db);
        snippetModel = new SnippetManager(db);

        userModel.register("user_a", "usera@example.com", "pass123", "pass123");
        userAId = (int) db.lastInsertId();

        userModel.register("user_b", "userb@example.com", "pass123", "pass123");
        userBId = (int) db.lastInsertId();
    }

    @AfterEach
    void tearDown() throws SQLException {
        if (connection != null && !connection.isClosed()) {
            connection.close();
        }
    }

    @Test
    void testCreateAndGetSnippetByIdWithTagDeduplicationAndLowercaseLanguage() throws SQLException {
        Object created = snippetModel.create(
                userAId,
                "PDO Connection Helper",
                "Reusable PDO setup",
                "$pdo = new PDO($dsn);",
                "PHP",
                "database, pdo, database,  auth "
        );
        assertEquals(Boolean.TRUE, created);

        Map<String, Object> list = snippetModel.getUserSnippets(userAId);
        assertEquals(1, list.get("total"));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> snippets = (List<Map<String, Object>>) list.get("snippets");
        int snippetId = ((Number) snippets.get(0).get("id")).intValue();

        Map<String, Object> fetched = snippetModel.getSnippetById(snippetId, userAId);
        assertInstanceOf(Map.class, fetched);
        assertEquals("PDO Connection Helper", fetched.get("title"));
        assertEquals("php", fetched.get("language"));

        List<String> tags = Arrays.stream(String.valueOf(fetched.get("tag_names")).split(","))
                .map(String::trim)
                .sorted()
                .toList();
        assertEquals(List.of("auth", "database", "pdo"), tags);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testGetUserSnippetsSearchLanguageTagFiltersAndPagination() throws SQLException {
        // Seed 12 snippets for User A
        for (int i = 1; i <= 10; i++) {
            snippetModel.create(
                    userAId,
                    "PHP Snippet " + i,
                    "Description item " + i,
                    "echo 'hello " + i + "';",
                    "php",
                    i <= 3 ? "backend, auth" : "backend"
            );
        }
        snippetModel.create(
                userAId,
                "Fetch Helper",
                "Async API caller",
                "fetch(\"/api/snippets.php\")",
                "javascript",
                "frontend, auth"
        );
        snippetModel.create(
                userAId,
                "Schema Index",
                "Table index SQL",
                "CREATE INDEX idx_title ON snippets(title);",
                "sql",
                "database"
        );

        // Page 1 & Page 2 pagination (limit 10, total 12)
        Map<String, Object> page1 = snippetModel.getUserSnippets(userAId, 1, 10);
        assertEquals(12, page1.get("total"));
        assertEquals(2.0, ((Number) page1.get("totalPages")).doubleValue());
        assertEquals(10, ((List<Map<String, Object>>) page1.get("snippets")).size());

        Map<String, Object> page2 = snippetModel.getUserSnippets(userAId, 2, 10);
        assertEquals(2, ((List<Map<String, Object>>) page2.get("snippets")).size());

        // Out-of-range page returns empty snippets cleanly
        Map<String, Object> page99 = snippetModel.getUserSnippets(userAId, 99, 10);
        assertEquals(12, page99.get("total"));
        assertEquals(List.of(), page99.get("snippets"));

        // Search in code body
        Map<String, Object> codeSearch = snippetModel.getUserSnippets(userAId, 1, 10, "CREATE INDEX");
        assertEquals(1, codeSearch.get("total"));
        List<Map<String, Object>> codeMatches = (List<Map<String, Object>>) codeSearch.get("snippets");
        assertEquals("Schema Index", codeMatches.get(0).get("title"));

        // Filter by language + tag combined
        Map<String, Object> combined = snippetModel.getUserSnippets(userAId, 1, 10, "", "php", "auth");
        assertEquals(3, combined.get("total"));

        // Search with no matches
        Map<String, Object> empty = snippetModel.getUserSnippets(userAId, 1, 10, "does_not_exist_xyz");
        assertEquals(0, empty.get("total"));
        assertEquals(List.of(), empty.get("snippets"));
    }

    @Test
    void testGetUserLanguagesReturnsDistinctSortedLanguages() throws SQLException {
        snippetModel.create(userAId, "S1", "", "SELECT 1;", "SQL", "");
        snippetModel.create(userAId, "S2", "", "echo 1;", "PHP", "");
        snippetModel.create(userAId, "S3", "", "echo 2;", "php", "");
        snippetModel.create(userBId, "S4", "", "print(1)", "python", "");

        List<String> languages = snippetModel.getUserLanguages(userAId);
        assertEquals(List.of("php", "sql"), languages);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testUpdateModifiesFieldsAndSyncsTags() throws SQLException {
        snippetModel.create(userAId, "Old Title", "Old Desc", "old();", "php", "alpha, beta");
        List<Map<String, Object>> list = (List<Map<String, Object>>) snippetModel.getUserSnippets(userAId).get("snippets");
        int snippetId = ((Number) list.get(0).get("id")).intValue();

        Object updated = snippetModel.update(
                snippetId,
                userAId,
                "New Title",
                "New Desc",
                "console.log(1);",
                "JavaScript",
                "beta, gamma"
        );
        assertEquals(Boolean.TRUE, updated);

        Map<String, Object> row = snippetModel.getSnippetById(snippetId, userAId);
        assertEquals("New Title", row.get("title"));
        assertEquals("New Desc", row.get("description"));
        assertEquals("console.log(1);", row.get("code"));
        assertEquals("javascript", row.get("language"));

        List<String> tags = Arrays.stream(String.valueOf(row.get("tag_names")).split(","))
                .map(String::trim)
                .sorted()
                .toList();
        assertEquals(List.of("beta", "gamma"), tags);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testDeleteRemovesSnippetAndCascadesSnippetTags() throws SQLException {
        snippetModel.create(userAId, "To Delete", "", "echo 1;", "php", "temp, cleanup");
        List<Map<String, Object>> list = (List<Map<String, Object>>) snippetModel.getUserSnippets(userAId).get("snippets");
        int snippetId = ((Number) list.get(0).get("id")).intValue();

        assertEquals(2, countSnippetTags(snippetId));
        assertTrue(snippetModel.delete(snippetId, userAId));

        assertNull(snippetModel.getSnippetById(snippetId, userAId));
        assertEquals(0, countSnippetTags(snippetId));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testOwnershipEnforcedOnGetSnippetByIdAndDeleteForOtherUser() throws SQLException {
        snippetModel.create(userAId, "Private Snippet", "", "secret();", "php", "private");
        List<Map<String, Object>> list = (List<Map<String, Object>>) snippetModel.getUserSnippets(userAId).get("snippets");
        int snippetId = ((Number) list.get(0).get("id")).intValue();

        // User B cannot view User A's snippet
        assertNull(snippetModel.getSnippetById(snippetId, userBId));

        // User B's delete call does not delete User A's snippet
        snippetModel.delete(snippetId, userBId);
        Map<String, Object> stillExists = snippetModel.getSnippetById(snippetId, userAId);
        assertInstanceOf(Map.class, stillExists);
        assertEquals("Private Snippet", stillExists.get("title"));
    }

    private int countSnippetTags(int snippetId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT COUNT(*) FROM snippet_tags WHERE snippet_id = ?")) {
            ps.setInt(1, snippetId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                return rs.getInt(1);
            }
        }
    }
}

