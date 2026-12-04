<?php

class User {
    private $pdo;

    public function __construct($pdo) {
        $this->pdo = $pdo;
    }

    /**
     * Register a new user
     * Returns true on success, or an error message string on failure
     */
    public function register($username, $email, $password, $confirm_password) {
        // Validate inputs
        if (empty($username) || empty($email) || empty($password) || empty($confirm_password)) {
            return "All fields are required.";
        }

        if (!filter_var($email, FILTER_VALIDATE_EMAIL)) {
            return "Invalid email format.";
        }

        if (strlen($password) < 6) {
            return "Password must be at least 6 characters.";
        }

        if ($password !== $confirm_password) {
            return "Passwords do not match.";
        }

        // Check if username already exists
        $stmt = $this->pdo->prepare("SELECT id FROM users WHERE username = ?");
        $stmt->execute([$username]);
        if ($stmt->fetch()) {
            return "Username already taken.";
        }

        // Check if email already exists
        $stmt = $this->pdo->prepare("SELECT id FROM users WHERE email = ?");
        $stmt->execute([$email]);
        if ($stmt->fetch()) {
            return "Email already registered.";
        }

        // Hash password and insert user
        $hashed_password = password_hash($password, PASSWORD_DEFAULT);

        $stmt = $this->pdo->prepare("INSERT INTO users (username, email, password) VALUES (?, ?, ?)");
        $stmt->execute([$username, $email, $hashed_password]);

        return true;
    }

    /**
     * Login a user by email OR username with rate limiting
     * Returns user data array on success, or an error message string on failure
     */
    public function login($identifier, $password, $ip_address = '127.0.0.1') {
        if (empty($identifier) || empty($password)) {
            return "All fields are required.";
        }

        // Check if IP or email is rate-limited (5 attempts in past 15 minutes)
        if ($this->isRateLimited($identifier, $ip_address)) {
            return "Too many failed login attempts. Please wait 15 minutes before trying again.";
        }

        // Find user by username OR email
        $stmt = $this->pdo->prepare("SELECT id, username, email, password, role, dark_mode FROM users WHERE email = ? OR username = ? LIMIT 1");
        $stmt->execute([$identifier, $identifier]);
        $user = $stmt->fetch();

        if ($user && empty($user['password'])) {
            return "This account uses Google Sign-In. Please click 'Continue with Google'.";
        }

        if (!$user || !password_verify($password, $user['password'])) {
            $this->recordFailedAttempt($identifier, $ip_address);
            return "Invalid username/email or password.";
        }

        // Success: clear previous failed attempts
        $this->clearLoginAttempts($user['email'], $ip_address);

        return $user;
    }

    /**
     * Check if 5 or more failed attempts occurred in the last 15 minutes
     */
    public function isRateLimited($identifier, $ip_address) {
        $sql = "SELECT COUNT(*) FROM login_attempts 
                WHERE (email = ? OR ip_address = ?) 
                AND attempted_at >= (NOW() - INTERVAL 15 MINUTE)";
        $stmt = $this->pdo->prepare($sql);
        $stmt->execute([$identifier, $ip_address]);
        $attempts = (int) $stmt->fetchColumn();
        return $attempts >= 5;
    }

    /**
     * Record a failed login attempt
     */
    private function recordFailedAttempt($identifier, $ip_address) {
        $stmt = $this->pdo->prepare("INSERT INTO login_attempts (email, ip_address) VALUES (?, ?)");
        $stmt->execute([$identifier, $ip_address]);
    }

    /**
     * Clear failed attempts on successful login
     */
    private function clearLoginAttempts($email, $ip_address) {
        $stmt = $this->pdo->prepare("DELETE FROM login_attempts WHERE email = ? OR ip_address = ?");
        $stmt->execute([$email, $ip_address]);
    }

    /**
     * Get user details by ID
     */
    public function getUserById($id) {
        $stmt = $this->pdo->prepare("SELECT id, username, email, role, dark_mode, (password IS NOT NULL) AS has_password, (google_id IS NOT NULL) AS has_google, created_at FROM users WHERE id = ?");
        $stmt->execute([$id]);
        return $stmt->fetch();
    }

    /**
     * Find or create a user authenticated via Google OAuth
     * Returns user data array on success, or an error message string on failure
     */
    public function loginOrRegisterWithGoogle($googleId, $email, $name = '') {
        if (empty($googleId) || empty($email)) {
            return "Google account did not return an email address.";
        }

        // 1. Check if user already linked with this Google ID
        $stmt = $this->pdo->prepare("SELECT id, username, email, role, dark_mode FROM users WHERE google_id = ? LIMIT 1");
        $stmt->execute([$googleId]);
        $user = $stmt->fetch();

        if ($user) {
            return $user;
        }

        // 2. Check if an account with the same email already exists -> link it
        $stmt = $this->pdo->prepare("SELECT id, username, email, role, dark_mode FROM users WHERE email = ? LIMIT 1");
        $stmt->execute([$email]);
        $existingUser = $stmt->fetch();

        if ($existingUser) {
            $linkStmt = $this->pdo->prepare("UPDATE users SET google_id = ? WHERE id = ?");
            $linkStmt->execute([$googleId, $existingUser['id']]);
            return $existingUser;
        }

        // 3. Create a brand-new user with a unique username
        $username = $this->generateUniqueUsername($name, $email);

        $insertStmt = $this->pdo->prepare("INSERT INTO users (username, email, password, google_id) VALUES (?, ?, NULL, ?)");
        $insertStmt->execute([$username, $email, $googleId]);
        $newId = $this->pdo->lastInsertId();

        $fetchStmt = $this->pdo->prepare("SELECT id, username, email, role, dark_mode FROM users WHERE id = ?");
        $fetchStmt->execute([$newId]);
        return $fetchStmt->fetch();
    }

    /**
     * Generate a clean, unique username from Google profile name or email
     */
    private function generateUniqueUsername($name, $email) {
        $base = strtolower(trim($name));
        $base = preg_replace('/[^a-z0-9_]/', '_', $base);
        $base = trim(preg_replace('/_+/', '_', $base), '_');

        if (strlen($base) < 3) {
            $emailPrefix = explode('@', $email)[0];
            $base = strtolower(preg_replace('/[^a-z0-9_]/', '_', $emailPrefix));
            $base = trim($base, '_') ?: 'coder';
        }

        $base = substr($base, 0, 40);
        $candidate = $base;
        $counter = 1;

        $checkStmt = $this->pdo->prepare("SELECT id FROM users WHERE username = ?");
        while (true) {
            $checkStmt->execute([$candidate]);
            if (!$checkStmt->fetch()) {
                return $candidate;
            }
            $candidate = $base . $counter;
            $counter++;
        }
    }

    /**
     * Update username and email
     */
    public function updateProfile($id, $username, $email) {
        if (empty($username) || empty($email)) {
            return "Username and email cannot be empty.";
        }

        if (!filter_var($email, FILTER_VALIDATE_EMAIL)) {
            return "Invalid email format.";
        }

        // Check if username taken by someone else
        $stmt = $this->pdo->prepare("SELECT id FROM users WHERE username = ? AND id != ?");
        $stmt->execute([$username, $id]);
        if ($stmt->fetch()) {
            return "Username already taken by another account.";
        }

        // Check if email taken by someone else
        $stmt = $this->pdo->prepare("SELECT id FROM users WHERE email = ? AND id != ?");
        $stmt->execute([$email, $id]);
        if ($stmt->fetch()) {
            return "Email already taken by another account.";
        }

        $updateStmt = $this->pdo->prepare("UPDATE users SET username = ?, email = ? WHERE id = ?");
        $updateStmt->execute([$username, $email, $id]);

        return true;
    }

    /**
     * Change or set user password securely
     */
    public function updatePassword($id, $current_password, $new_password, $confirm_password) {
        if (empty($new_password) || empty($confirm_password)) {
            return "All password fields are required.";
        }

        if (strlen($new_password) < 6) {
            return "New password must be at least 6 characters.";
        }

        if ($new_password !== $confirm_password) {
            return "New passwords do not match.";
        }

        // Fetch current password hash
        $stmt = $this->pdo->prepare("SELECT password FROM users WHERE id = ?");
        $stmt->execute([$id]);
        $user = $stmt->fetch();

        if (!$user) {
            return "User not found.";
        }

        // Require current password only if user already has a local password
        if (!empty($user['password'])) {
            if (empty($current_password)) {
                return "All password fields are required.";
            }
            if (!password_verify($current_password, $user['password'])) {
                return "Current password is incorrect.";
            }
        }

        // Hash new password and update
        $hashed = password_hash($new_password, PASSWORD_DEFAULT);
        $updateStmt = $this->pdo->prepare("UPDATE users SET password = ? WHERE id = ?");
        $updateStmt->execute([$hashed, $id]);

        return true;
    }
}
