package com.codesnipvault.svt.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Centralized configuration and database helpers for the SV&amp;T Java test suite.
 */
public final class TestConfig {

    public static final String TEST_DB_NAME = System.getProperty("codesnip.test.db.name", "codesnip_vault_test");
    public static final String TEST_DB_URL = System.getProperty(
            "codesnip.test.db.url",
            "jdbc:mysql://localhost:3306/" + TEST_DB_NAME + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
    );
    public static final String APP_DB_URL = System.getProperty(
            "codesnip.app.db.url",
            "jdbc:mysql://localhost:3306/codesnip_vault?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
    );
    public static final String DB_USER = System.getProperty("codesnip.db.user", "root");
    public static final String DB_PASS = System.getProperty("codesnip.db.pass", "");
    public static final String BASE_URL = System.getProperty("codesnip.base.url", "http://localhost/codesnip-vault");

    private TestConfig() {
    }

    public static Connection getTestConnection() throws SQLException {
        return DriverManager.getConnection(TEST_DB_URL, DB_USER, DB_PASS);
    }

    public static Connection getAppConnection() throws SQLException {
        return DriverManager.getConnection(APP_DB_URL, DB_USER, DB_PASS);
    }

    /**
     * Truncates all tables in the dedicated test database safely before each integration test.
     */
    public static void resetTestDatabase(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            String activeDb = null;
            try (ResultSet rs = stmt.executeQuery("SELECT DATABASE()")) {
                if (rs.next()) {
                    activeDb = rs.getString(1);
                }
            }

            if (!TEST_DB_NAME.equals(activeDb)) {
                throw new IllegalStateException(
                        "Refusing to reset database \"" + activeDb + "\"; expected \"" + TEST_DB_NAME + "\"."
                );
            }

            stmt.execute("SET FOREIGN_KEY_CHECKS = 0");
            stmt.execute("TRUNCATE TABLE login_attempts");
            stmt.execute("TRUNCATE TABLE snippet_tags");
            stmt.execute("TRUNCATE TABLE tags");
            stmt.execute("TRUNCATE TABLE snippets");
            stmt.execute("TRUNCATE TABLE users");
            stmt.execute("SET FOREIGN_KEY_CHECKS = 1");
        }
    }
}

