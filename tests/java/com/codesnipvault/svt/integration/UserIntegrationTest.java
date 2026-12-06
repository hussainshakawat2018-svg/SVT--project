package com.codesnipvault.svt.integration;

import com.codesnipvault.svt.support.DatabaseGateway;
import com.codesnipvault.svt.support.JdbcDatabaseGateway;
import com.codesnipvault.svt.support.TestConfig;
import com.codesnipvault.svt.support.UserManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserIntegrationTest {

    private Connection connection;
    private DatabaseGateway db;
    private UserManager userModel;

    @BeforeEach
    void setUp() throws SQLException {
        connection = TestConfig.getTestConnection();
        TestConfig.resetTestDatabase(connection);
        db = new JdbcDatabaseGateway(connection);
        userModel = new UserManager(db);
    }

    @AfterEach
    void tearDown() throws SQLException {
        if (connection != null && !connection.isClosed()) {
            connection.close();
        }
    }

    @Test
    void testRegisterStoresHashedPasswordAndLoginWorksByEmailAndUsername() throws SQLException {
        Object registered = userModel.register("alice", "alice@example.com", "secret123", "secret123");
        assertEquals(Boolean.TRUE, registered);

        String hash;
        try (PreparedStatement ps = connection.prepareStatement("SELECT password FROM users WHERE email = ?")) {
            ps.setString(1, "alice@example.com");
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                hash = rs.getString(1);
            }
        }

        assertNotEquals("secret123", hash);
        assertTrue(hash.startsWith("$2y$"));
        assertTrue(UserManager.verifyPassword("secret123", hash));

        @SuppressWarnings("unchecked")
        Map<String, Object> byEmail = assertInstanceOf(
                Map.class,
                userModel.login("alice@example.com", "secret123", "127.0.0.1")
        );
        assertEquals("alice", byEmail.get("username"));

        @SuppressWarnings("unchecked")
        Map<String, Object> byUsername = assertInstanceOf(
                Map.class,
                userModel.login("alice", "secret123", "127.0.0.1")
        );
        assertEquals("alice@example.com", byUsername.get("email"));
    }

    @Test
    void testRegisterRejectsDuplicateUsernameAndDuplicateEmail() throws SQLException {
        assertEquals(Boolean.TRUE, userModel.register("alice", "alice@example.com", "secret123", "secret123"));

        Object dupUser = userModel.register("alice", "other@example.com", "secret123", "secret123");
        assertEquals("Username already taken.", dupUser);

        Object dupEmail = userModel.register("alice2", "alice@example.com", "secret123", "secret123");
        assertEquals("Email already registered.", dupEmail);
    }

    @Test
    void testLoginRateLimitBlocksSixthAttemptAndClearsOnSuccess() throws SQLException {
        userModel.register("bob", "bob@example.com", "correct123", "correct123");

        for (int i = 1; i <= 5; i++) {
            Object res = userModel.login("bob@example.com", "wrongpass", "192.168.1.10");
            assertEquals("Invalid username/email or password.", res);
        }

        assertTrue(userModel.isRateLimited("bob@example.com", "192.168.1.10"));

        // Even with the correct password, the 6th attempt must be blocked
        Object blocked = userModel.login("bob@example.com", "correct123", "192.168.1.10");
        assertEquals("Too many failed login attempts. Please wait 15 minutes before trying again.", blocked);

        // Clear attempts and verify login succeeds again and resets counter
        try (Statement stmt = connection.createStatement()) {
            stmt.execute("TRUNCATE TABLE login_attempts");
        }
        userModel.login("bob@example.com", "wrongpass", "192.168.1.10");
        assertFalse(userModel.isRateLimited("bob@example.com", "192.168.1.10"));

        Object ok = userModel.login("bob@example.com", "correct123", "192.168.1.10");
        assertInstanceOf(Map.class, ok);

        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM login_attempts")) {
            assertTrue(rs.next());
            assertEquals(0, rs.getInt(1));
        }
    }

    @Test
    void testGetUserByIdReturnsExpectedFlagsAndNullWhenMissing() throws SQLException {
        userModel.register("charlie", "charlie@example.com", "pass123", "pass123");
        int id = (int) db.lastInsertId();

        Map<String, Object> found = userModel.getUserById(id);
        assertInstanceOf(Map.class, found);
        assertEquals("charlie", found.get("username"));
        assertEquals(1, ((Number) found.get("has_password")).intValue());
        assertEquals(0, ((Number) found.get("has_google")).intValue());

        assertNull(userModel.getUserById(999999));
    }

    @Test
    void testLoginOrRegisterWithGoogleCreatesNewLinksExistingAndHandlesUsernameCollision() throws SQLException {
        // 1. Existing local user with same email gets linked to Google ID
        userModel.register("john_doe", "john@example.com", "pass123", "pass123");
        @SuppressWarnings("unchecked")
        Map<String, Object> linked = assertInstanceOf(
                Map.class,
                userModel.loginOrRegisterWithGoogle("g-111", "john@example.com", "John Doe")
        );
        assertEquals("john_doe", linked.get("username"));

        // 2. Subsequent login with same Google ID returns same user directly
        @SuppressWarnings("unchecked")
        Map<String, Object> returned = assertInstanceOf(
                Map.class,
                userModel.loginOrRegisterWithGoogle("g-111", "john@example.com", "John Doe")
        );
        assertEquals(((Number) linked.get("id")).longValue(), ((Number) returned.get("id")).longValue());

        // 3. Brand-new Google user whose sanitized name collides with 'john_doe' gets unique suffix
        @SuppressWarnings("unchecked")
        Map<String, Object> created = assertInstanceOf(
                Map.class,
                userModel.loginOrRegisterWithGoogle("g-222", "john2@example.com", "John Doe")
        );
        assertEquals("john_doe1", created.get("username"));

        // 4. Google-only user cannot log in via local password
        Object localAttempt = userModel.login("john2@example.com", "anything", "127.0.0.1");
        assertEquals("This account uses Google Sign-In. Please click 'Continue with Google'.", localAttempt);
    }

    @Test
    void testUpdateProfileSucceedsAndRejectsDuplicatesFromOtherUser() throws SQLException {
        userModel.register("user1", "user1@example.com", "pass123", "pass123");
        int user1Id = (int) db.lastInsertId();

        userModel.register("user2", "user2@example.com", "pass123", "pass123");

        assertEquals(
                "Username already taken by another account.",
                userModel.updateProfile(user1Id, "user2", "user1@example.com")
        );
        assertEquals(
                "Email already taken by another account.",
                userModel.updateProfile(user1Id, "user1", "user2@example.com")
        );

        assertEquals(Boolean.TRUE, userModel.updateProfile(user1Id, "user1_updated", "user1_new@example.com"));
        Map<String, Object> updated = userModel.getUserById(user1Id);
        assertEquals("user1_updated", updated.get("username"));
        assertEquals("user1_new@example.com", updated.get("email"));
    }

    @Test
    void testUpdatePasswordChecksCurrentPasswordRejectsWrongAndAllowsGoogleUserToSetPassword() throws SQLException {
        userModel.register("dana", "dana@example.com", "oldpass1", "oldpass1");
        int danaId = (int) db.lastInsertId();

        assertEquals("User not found.", userModel.updatePassword(999999, "oldpass1", "newpass1", "newpass1"));
        assertEquals("All password fields are required.", userModel.updatePassword(danaId, "", "newpass1", "newpass1"));
        assertEquals("Current password is incorrect.", userModel.updatePassword(danaId, "wrongold", "newpass1", "newpass1"));

        assertEquals(Boolean.TRUE, userModel.updatePassword(danaId, "oldpass1", "newpass1", "newpass1"));
        assertInstanceOf(Map.class, userModel.login("dana@example.com", "newpass1", "127.0.0.1"));

        // Google-only user can set an initial password with empty currentPassword
        @SuppressWarnings("unchecked")
        Map<String, Object> googleUser = assertInstanceOf(
                Map.class,
                userModel.loginOrRegisterWithGoogle("g-999", "guser@example.com", "G User")
        );
        int googleUserId = ((Number) googleUser.get("id")).intValue();
        assertEquals(Boolean.TRUE, userModel.updatePassword(googleUserId, "", "setpass1", "setpass1"));
        assertInstanceOf(Map.class, userModel.login("guser@example.com", "setpass1", "127.0.0.1"));
    }
}

