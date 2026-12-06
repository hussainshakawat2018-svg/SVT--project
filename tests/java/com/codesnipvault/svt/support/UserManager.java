package com.codesnipvault.svt.support;

import at.favre.lib.crypto.bcrypt.BCrypt;

import java.sql.SQLException;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Java test counterpart mirroring {@code classes/User.php} against {@link DatabaseGateway}.
 */
public class UserManager {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private final DatabaseGateway db;

    public UserManager(DatabaseGateway db) {
        this.db = db;
    }

    /**
     * Register a new user. Returns {@code Boolean.TRUE} on success, or an error message string on failure.
     */
    public Object register(String username, String email, String password, String confirmPassword) throws SQLException {
        if (isEmpty(username) || isEmpty(email) || isEmpty(password) || isEmpty(confirmPassword)) {
            return "All fields are required.";
        }

        if (!isValidEmail(email)) {
            return "Invalid email format.";
        }

        if (password.length() < 6) {
            return "Password must be at least 6 characters.";
        }

        if (!password.equals(confirmPassword)) {
            return "Passwords do not match.";
        }

        StatementGateway userCheck = db.prepare("SELECT id FROM users WHERE username = ?");
        userCheck.execute(username);
        if (userCheck.fetch() != null) {
            return "Username already taken.";
        }

        StatementGateway emailCheck = db.prepare("SELECT id FROM users WHERE email = ?");
        emailCheck.execute(email);
        if (emailCheck.fetch() != null) {
            return "Email already registered.";
        }

        String hashedPassword = hashPassword(password);

        StatementGateway insertStmt = db.prepare("INSERT INTO users (username, email, password) VALUES (?, ?, ?)");
        insertStmt.execute(username, email, hashedPassword);

        return Boolean.TRUE;
    }

    /**
     * Login a user by email OR username with rate limiting.
     * Returns user data map on success, or an error message string on failure.
     */
    public Object login(String identifier, String password, String ipAddress) throws SQLException {
        String effectiveIp = isEmpty(ipAddress) ? "127.0.0.1" : ipAddress;

        if (isEmpty(identifier) || isEmpty(password)) {
            return "All fields are required.";
        }

        if (isRateLimited(identifier, effectiveIp)) {
            return "Too many failed login attempts. Please wait 15 minutes before trying again.";
        }

        StatementGateway stmt = db.prepare(
                "SELECT id, username, email, password, role, dark_mode FROM users WHERE email = ? OR username = ? LIMIT 1"
        );
        stmt.execute(identifier, identifier);
        Map<String, Object> user = stmt.fetch();

        String storedPassword = user == null ? null : asString(user.get("password"));
        if (user != null && isEmpty(storedPassword)) {
            return "This account uses Google Sign-In. Please click 'Continue with Google'.";
        }

        if (user == null || !verifyPassword(password, storedPassword)) {
            recordFailedAttempt(identifier, effectiveIp);
            return "Invalid username/email or password.";
        }

        clearLoginAttempts(asString(user.get("email")), effectiveIp);
        return user;
    }

    public Object login(String identifier, String password) throws SQLException {
        return login(identifier, password, "127.0.0.1");
    }

    /**
     * Check if 5 or more failed attempts occurred in the last 15 minutes.
     */
    public boolean isRateLimited(String identifier, String ipAddress) throws SQLException {
        String sql = "SELECT COUNT(*) FROM login_attempts "
                + "WHERE (email = ? OR ip_address = ?) "
                + "AND attempted_at >= (NOW() - INTERVAL 15 MINUTE)";
        StatementGateway stmt = db.prepare(sql);
        stmt.execute(identifier, ipAddress);
        Object countObj = stmt.fetchColumn();
        long attempts = countObj instanceof Number n ? n.longValue() : Long.parseLong(String.valueOf(countObj));
        return attempts >= 5;
    }

    private void recordFailedAttempt(String identifier, String ipAddress) throws SQLException {
        StatementGateway stmt = db.prepare("INSERT INTO login_attempts (email, ip_address) VALUES (?, ?)");
        stmt.execute(identifier, ipAddress);
    }

    private void clearLoginAttempts(String email, String ipAddress) throws SQLException {
        StatementGateway stmt = db.prepare("DELETE FROM login_attempts WHERE email = ? OR ip_address = ?");
        stmt.execute(email, ipAddress);
    }

    public Map<String, Object> getUserById(int id) throws SQLException {
        StatementGateway stmt = db.prepare(
                "SELECT id, username, email, role, dark_mode, (password IS NOT NULL) AS has_password, "
                        + "(google_id IS NOT NULL) AS has_google, created_at FROM users WHERE id = ?"
        );
        stmt.execute(id);
        return stmt.fetch();
    }

    public Object loginOrRegisterWithGoogle(String googleId, String email, String name) throws SQLException {
        if (isEmpty(googleId) || isEmpty(email)) {
            return "Google account did not return an email address.";
        }

        StatementGateway byGoogle = db.prepare(
                "SELECT id, username, email, role, dark_mode FROM users WHERE google_id = ? LIMIT 1"
        );
        byGoogle.execute(googleId);
        Map<String, Object> user = byGoogle.fetch();
        if (user != null) {
            return user;
        }

        StatementGateway byEmail = db.prepare(
                "SELECT id, username, email, role, dark_mode FROM users WHERE email = ? LIMIT 1"
        );
        byEmail.execute(email);
        Map<String, Object> existingUser = byEmail.fetch();
        if (existingUser != null) {
            StatementGateway linkStmt = db.prepare("UPDATE users SET google_id = ? WHERE id = ?");
            linkStmt.execute(googleId, existingUser.get("id"));
            return existingUser;
        }

        String username = generateUniqueUsername(name == null ? "" : name, email);
        StatementGateway insertStmt = db.prepare(
                "INSERT INTO users (username, email, password, google_id) VALUES (?, ?, NULL, ?)"
        );
        insertStmt.execute(username, email, googleId);
        long newId = db.lastInsertId();

        StatementGateway fetchStmt = db.prepare(
                "SELECT id, username, email, role, dark_mode FROM users WHERE id = ?"
        );
        fetchStmt.execute(newId);
        return fetchStmt.fetch();
    }

    private String generateUniqueUsername(String name, String email) throws SQLException {
        String base = name.trim().toLowerCase()
                .replaceAll("[^a-z0-9_]", "_")
                .replaceAll("_+", "_")
                .replaceAll("^_+|_+$", "");

        if (base.length() < 3) {
            String emailPrefix = email.split("@", 2)[0];
            base = emailPrefix.toLowerCase()
                    .replaceAll("[^a-z0-9_]", "_")
                    .replaceAll("^_+|_+$", "");
            if (base.isEmpty()) {
                base = "coder";
            }
        }

        if (base.length() > 40) {
            base = base.substring(0, 40);
        }

        String candidate = base;
        int counter = 1;

        StatementGateway checkStmt = db.prepare("SELECT id FROM users WHERE username = ?");
        while (true) {
            checkStmt.execute(candidate);
            if (checkStmt.fetch() == null) {
                return candidate;
            }
            candidate = base + counter;
            counter++;
        }
    }

    public Object updateProfile(int id, String username, String email) throws SQLException {
        if (isEmpty(username) || isEmpty(email)) {
            return "Username and email cannot be empty.";
        }

        if (!isValidEmail(email)) {
            return "Invalid email format.";
        }

        StatementGateway userStmt = db.prepare("SELECT id FROM users WHERE username = ? AND id != ?");
        userStmt.execute(username, id);
        if (userStmt.fetch() != null) {
            return "Username already taken by another account.";
        }

        StatementGateway emailStmt = db.prepare("SELECT id FROM users WHERE email = ? AND id != ?");
        emailStmt.execute(email, id);
        if (emailStmt.fetch() != null) {
            return "Email already taken by another account.";
        }

        StatementGateway updateStmt = db.prepare("UPDATE users SET username = ?, email = ? WHERE id = ?");
        updateStmt.execute(username, email, id);

        return Boolean.TRUE;
    }

    public Object updatePassword(int id, String currentPassword, String newPassword, String confirmPassword)
            throws SQLException {
        if (isEmpty(newPassword) || isEmpty(confirmPassword)) {
            return "All password fields are required.";
        }

        if (newPassword.length() < 6) {
            return "New password must be at least 6 characters.";
        }

        if (!newPassword.equals(confirmPassword)) {
            return "New passwords do not match.";
        }

        StatementGateway stmt = db.prepare("SELECT password FROM users WHERE id = ?");
        stmt.execute(id);
        Map<String, Object> user = stmt.fetch();

        if (user == null) {
            return "User not found.";
        }

        String existingHash = asString(user.get("password"));
        if (!isEmpty(existingHash)) {
            if (isEmpty(currentPassword)) {
                return "All password fields are required.";
            }
            if (!verifyPassword(currentPassword, existingHash)) {
                return "Current password is incorrect.";
            }
        }

        String hashed = hashPassword(newPassword);
        StatementGateway updateStmt = db.prepare("UPDATE users SET password = ? WHERE id = ?");
        updateStmt.execute(hashed, id);

        return Boolean.TRUE;
    }

    public static String hashPassword(String plainPassword) {
        return BCrypt.with(BCrypt.Version.VERSION_2Y).hashToString(10, plainPassword.toCharArray());
    }

    public static boolean verifyPassword(String plainPassword, String hash) {
        if (plainPassword == null || hash == null || hash.isEmpty()) {
            return false;
        }
        return BCrypt.verifyer().verify(plainPassword.toCharArray(), hash).verified;
    }

    private static boolean isValidEmail(String email) {
        return email != null && EMAIL_PATTERN.matcher(email).matches();
    }

    private static boolean isEmpty(String value) {
        return value == null || value.isEmpty();
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}

