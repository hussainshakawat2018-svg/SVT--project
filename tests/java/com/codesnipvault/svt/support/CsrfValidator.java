package com.codesnipvault.svt.support;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Map;

/**
 * Java test counterpart mirroring {@code classes/Csrf.php}.
 */
public final class CsrfValidator {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String SESSION_KEY = "csrf_token";

    private CsrfValidator() {
    }

    public static String getToken(Map<String, String> session) {
        String existing = session.get(SESSION_KEY);
        if (existing == null || existing.isEmpty()) {
            byte[] bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            StringBuilder hex = new StringBuilder(64);
            for (byte b : bytes) {
                hex.append(String.format("%02x", b));
            }
            existing = hex.toString();
            session.put(SESSION_KEY, existing);
        }
        return existing;
    }

    public static String field(Map<String, String> session) {
        String token = getToken(session);
        return "<input type=\"hidden\" name=\"csrf_token\" value=\"" + escapeHtml(token) + "\">";
    }

    public static boolean validate(Map<String, String> session, String submittedToken) {
        String sessionToken = session.get(SESSION_KEY);
        if (sessionToken == null || sessionToken.isEmpty() || submittedToken == null || submittedToken.isEmpty()) {
            return false;
        }
        return MessageDigest.isEqual(
                sessionToken.getBytes(StandardCharsets.UTF_8),
                submittedToken.getBytes(StandardCharsets.UTF_8)
        );
    }

    private static String escapeHtml(String value) {
        return value
                .replace("&", "&amp;")
                .replace("\"", "&quot;")
                .replace("'", "&#039;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }
}

