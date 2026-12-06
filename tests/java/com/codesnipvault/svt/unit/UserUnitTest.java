package com.codesnipvault.svt.unit;

import com.codesnipvault.svt.support.DatabaseGateway;
import com.codesnipvault.svt.support.StatementGateway;
import com.codesnipvault.svt.support.UserManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.junit.jupiter.MockitoExtension;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserUnitTest {

    // =========================================================================
    // 1. Black-Box EP / BVA: UserManager.register() input validation
    // =========================================================================

    @ParameterizedTest(name = "[{index}] username={0}, email={1} -> {4}")
    @MethodSource("invalidRegisterInputsProvider")
    void testRegisterValidationRejectsInvalidInputs(
            String username,
            String email,
            String password,
            String confirmPassword,
            String expectedError
    ) throws SQLException {
        DatabaseGateway db = mock(DatabaseGateway.class);

        UserManager user = new UserManager(db);
        Object result = user.register(username, email, password, confirmPassword);

        verify(db, never()).prepare(anyString());
        assertEquals(expectedError, result);
    }

    static Stream<Arguments> invalidRegisterInputsProvider() {
        return Stream.of(
                Arguments.of("", "alice@example.com", "secret1", "secret1", "All fields are required."),
                Arguments.of("alice", "", "secret1", "secret1", "All fields are required."),
                Arguments.of("alice", "alice@example.com", "", "secret1", "All fields are required."),
                Arguments.of("alice", "alice@example.com", "secret1", "", "All fields are required."),
                Arguments.of("alice", "aliceexample.com", "secret1", "secret1", "Invalid email format."),
                Arguments.of("alice", "@example.com", "secret1", "secret1", "Invalid email format."),
                Arguments.of("alice", "alice@localhost", "secret1", "secret1", "Invalid email format."),
                Arguments.of("alice", "alice@example.com", "a", "a", "Password must be at least 6 characters."),
                Arguments.of("alice", "alice@example.com", "12345", "12345", "Password must be at least 6 characters."),
                Arguments.of("alice", "alice@example.com", "123456", "654321", "Passwords do not match.")
        );
    }

    // =========================================================================
    // 2. Black-Box EP / BVA: updateProfile(), updatePassword() & Google login
    // =========================================================================

    @ParameterizedTest(name = "[{index}] username={0}, email={1} -> {2}")
    @MethodSource("invalidProfileInputsProvider")
    void testUpdateProfileValidationRejectsInvalidInputs(
            String username,
            String email,
            String expectedError
    ) throws SQLException {
        DatabaseGateway db = mock(DatabaseGateway.class);

        UserManager user = new UserManager(db);
        Object result = user.updateProfile(1, username, email);

        verify(db, never()).prepare(anyString());
        assertEquals(expectedError, result);
    }

    static Stream<Arguments> invalidProfileInputsProvider() {
        return Stream.of(
                Arguments.of("", "alice@example.com", "Username and email cannot be empty."),
                Arguments.of("alice", "", "Username and email cannot be empty."),
                Arguments.of("alice", "not-an-email", "Invalid email format.")
        );
    }

    @ParameterizedTest(name = "[{index}] newPassword={1} -> {3}")
    @MethodSource("invalidUpdatePasswordInputsProvider")
    void testUpdatePasswordValidationRejectsInvalidInputs(
            String currentPassword,
            String newPassword,
            String confirmPassword,
            String expectedError
    ) throws SQLException {
        DatabaseGateway db = mock(DatabaseGateway.class);

        UserManager user = new UserManager(db);
        Object result = user.updatePassword(1, currentPassword, newPassword, confirmPassword);

        verify(db, never()).prepare(anyString());
        assertEquals(expectedError, result);
    }

    static Stream<Arguments> invalidUpdatePasswordInputsProvider() {
        return Stream.of(
                Arguments.of("oldpass", "", "123456", "All password fields are required."),
                Arguments.of("oldpass", "123456", "", "All password fields are required."),
                Arguments.of("oldpass", "12345", "12345", "New password must be at least 6 characters."),
                Arguments.of("oldpass", "123456", "654321", "New passwords do not match.")
        );
    }

    @ParameterizedTest(name = "[{index}] googleId={0}, email={1}")
    @MethodSource("invalidGoogleLoginInputsProvider")
    void testLoginOrRegisterWithGoogleRejectsMissingIdentity(String googleId, String email) throws SQLException {
        DatabaseGateway db = mock(DatabaseGateway.class);

        UserManager user = new UserManager(db);
        Object result = user.loginOrRegisterWithGoogle(googleId, email, "Tester");

        verify(db, never()).prepare(anyString());
        assertEquals("Google account did not return an email address.", result);
    }

    static Stream<Arguments> invalidGoogleLoginInputsProvider() {
        return Stream.of(
                Arguments.of("", "user@example.com"),
                Arguments.of("google-123", ""),
                Arguments.of("", "")
        );
    }

    // =========================================================================
    // 3. Mockito Mock + BVA: UserManager.isRateLimited()
    // =========================================================================

    @ParameterizedTest(name = "[{index}] attempts={0} -> limited={1}")
    @MethodSource("rateLimitBoundaryProvider")
    void testIsRateLimitedBoundaryValues(int attemptCount, boolean expectedLimited) throws SQLException {
        StatementGateway stmt = mock(StatementGateway.class);
        when(stmt.execute("alice@example.com", "127.0.0.1")).thenReturn(true);
        when(stmt.fetchColumn()).thenReturn(attemptCount);

        DatabaseGateway db = mock(DatabaseGateway.class);
        when(db.prepare(argThat(sql -> sql != null && sql.contains("FROM login_attempts")))).thenReturn(stmt);

        UserManager user = new UserManager(db);
        assertEquals(expectedLimited, user.isRateLimited("alice@example.com", "127.0.0.1"));

        verify(db, times(1)).prepare(argThat(sql -> sql != null && sql.contains("FROM login_attempts")));
        verify(stmt, times(1)).execute("alice@example.com", "127.0.0.1");
        verify(stmt, times(1)).fetchColumn();
    }

    static Stream<Arguments> rateLimitBoundaryProvider() {
        return Stream.of(
                Arguments.of(0, false),
                Arguments.of(4, false),
                Arguments.of(5, true),
                Arguments.of(6, true)
        );
    }

    // =========================================================================
    // 4. White-Box / Basis Path Testing: UserManager.login() (V(G) = 6 paths)
    // =========================================================================

    /**
     * Basis Path 1: Decision 1 TRUE (empty identifier or password)
     */
    @Test
    void testLoginBasisPath1EmptyCredentials() throws SQLException {
        DatabaseGateway db = mock(DatabaseGateway.class);

        UserManager user = new UserManager(db);
        assertEquals("All fields are required.", user.login("", "secret123"));
        assertEquals("All fields are required.", user.login("alice", ""));

        verify(db, never()).prepare(anyString());
    }

    /**
     * Basis Path 2: Decision 1 FALSE -> Decision 2 TRUE (rate limited >= 5 attempts)
     */
    @Test
    void testLoginBasisPath2RateLimited() throws SQLException {
        StatementGateway rateStmt = mock(StatementGateway.class);
        when(rateStmt.fetchColumn()).thenReturn(5);

        DatabaseGateway db = mock(DatabaseGateway.class);
        when(db.prepare(anyString())).thenReturn(rateStmt);

        UserManager user = new UserManager(db);
        Object result = user.login("alice", "secret123", "10.0.0.1");

        assertEquals("Too many failed login attempts. Please wait 15 minutes before trying again.", result);
        verify(db, times(1)).prepare(anyString());
        verify(rateStmt, times(1)).execute("alice", "10.0.0.1");
    }

    /**
     * Basis Path 3: D1 FALSE -> D2 FALSE -> Decision 3 TRUE (Google-only account with empty password)
     */
    @Test
    void testLoginBasisPath3GoogleOnlyAccount() throws SQLException {
        StatementGateway rateStmt = mock(StatementGateway.class);
        when(rateStmt.execute("google@example.com", "127.0.0.1")).thenReturn(true);
        when(rateStmt.fetchColumn()).thenReturn(0);

        Map<String, Object> googleUser = new LinkedHashMap<>();
        googleUser.put("id", 10);
        googleUser.put("username", "google_user");
        googleUser.put("email", "google@example.com");
        googleUser.put("password", null);
        googleUser.put("role", "user");
        googleUser.put("dark_mode", 0);

        StatementGateway userStmt = mock(StatementGateway.class);
        when(userStmt.fetch()).thenReturn(googleUser);

        DatabaseGateway db = mock(DatabaseGateway.class);
        when(db.prepare(anyString())).thenReturn(rateStmt, userStmt);

        UserManager user = new UserManager(db);
        Object result = user.login("google@example.com", "anypass", "127.0.0.1");

        assertEquals("This account uses Google Sign-In. Please click 'Continue with Google'.", result);
        verify(db, times(2)).prepare(anyString());
        verify(userStmt, times(1)).execute("google@example.com", "google@example.com");
    }

    /**
     * Basis Path 4: D1 FALSE -> D2 FALSE -> D3 FALSE -> Decision 4 TRUE (user not found)
     */
    @Test
    void testLoginBasisPath4UserNotFoundRecordsAttempt() throws SQLException {
        StatementGateway rateStmt = mock(StatementGateway.class);
        when(rateStmt.execute("nobody@example.com", "127.0.0.1")).thenReturn(true);
        when(rateStmt.fetchColumn()).thenReturn(0);

        StatementGateway userStmt = mock(StatementGateway.class);
        when(userStmt.execute("nobody@example.com", "nobody@example.com")).thenReturn(true);
        when(userStmt.fetch()).thenReturn(null);

        StatementGateway insertAttemptStmt = mock(StatementGateway.class);

        DatabaseGateway db = mock(DatabaseGateway.class);
        when(db.prepare(anyString())).thenReturn(rateStmt, userStmt, insertAttemptStmt);

        UserManager user = new UserManager(db);
        Object result = user.login("nobody@example.com", "secret123", "127.0.0.1");

        assertEquals("Invalid username/email or password.", result);
        verify(db, times(3)).prepare(anyString());
        verify(insertAttemptStmt, times(1)).execute("nobody@example.com", "127.0.0.1");
    }

    /**
     * Basis Path 5: D1..D4 FALSE -> Decision 5 TRUE (wrong password)
     */
    @Test
    void testLoginBasisPath5WrongPasswordRecordsAttempt() throws SQLException {
        StatementGateway rateStmt = mock(StatementGateway.class);
        when(rateStmt.execute("alice", "127.0.0.1")).thenReturn(true);
        when(rateStmt.fetchColumn()).thenReturn(1);

        Map<String, Object> storedUser = new LinkedHashMap<>();
        storedUser.put("id", 2);
        storedUser.put("username", "alice");
        storedUser.put("email", "alice@example.com");
        storedUser.put("password", UserManager.hashPassword("correct123"));
        storedUser.put("role", "user");
        storedUser.put("dark_mode", 0);

        StatementGateway userStmt = mock(StatementGateway.class);
        when(userStmt.execute("alice", "alice")).thenReturn(true);
        when(userStmt.fetch()).thenReturn(storedUser);

        StatementGateway insertAttemptStmt = mock(StatementGateway.class);

        DatabaseGateway db = mock(DatabaseGateway.class);
        when(db.prepare(anyString())).thenReturn(rateStmt, userStmt, insertAttemptStmt);

        UserManager user = new UserManager(db);
        Object result = user.login("alice", "wrongpass", "127.0.0.1");

        assertEquals("Invalid username/email or password.", result);
        verify(db, times(3)).prepare(anyString());
        verify(insertAttemptStmt, times(1)).execute("alice", "127.0.0.1");
    }

    /**
     * Basis Path 6: All failure decisions FALSE -> clears attempts and returns user map
     */
    @Test
    void testLoginBasisPath6ValidCredentialsClearsAttemptsAndReturnsUser() throws SQLException {
        Map<String, Object> expectedUser = new LinkedHashMap<>();
        expectedUser.put("id", 1);
        expectedUser.put("username", "alice");
        expectedUser.put("email", "alice@example.com");
        expectedUser.put("password", UserManager.hashPassword("correct123"));
        expectedUser.put("role", "user");
        expectedUser.put("dark_mode", 1);

        StatementGateway rateStmt = mock(StatementGateway.class);
        when(rateStmt.execute("alice", "127.0.0.1")).thenReturn(true);
        when(rateStmt.fetchColumn()).thenReturn(2);

        StatementGateway userStmt = mock(StatementGateway.class);
        when(userStmt.execute("alice", "alice")).thenReturn(true);
        when(userStmt.fetch()).thenReturn(expectedUser);

        StatementGateway clearStmt = mock(StatementGateway.class);

        DatabaseGateway db = mock(DatabaseGateway.class);
        when(db.prepare(anyString())).thenReturn(rateStmt, userStmt, clearStmt);

        UserManager user = new UserManager(db);
        Object result = user.login("alice", "correct123", "127.0.0.1");

        @SuppressWarnings("unchecked")
        Map<String, Object> userMap = assertInstanceOf(Map.class, result);
        assertEquals("alice", userMap.get("username"));
        assertEquals("alice@example.com", userMap.get("email"));
        verify(db, times(3)).prepare(anyString());
        verify(clearStmt, times(1)).execute("alice@example.com", "127.0.0.1");
    }
}

