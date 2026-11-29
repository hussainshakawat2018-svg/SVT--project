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
}
