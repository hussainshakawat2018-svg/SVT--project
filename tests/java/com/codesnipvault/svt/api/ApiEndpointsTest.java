package com.codesnipvault.svt.api;

import com.codesnipvault.svt.support.TestConfig;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiEndpointsTest {

    private static final Gson GSON = new Gson();
    private static final Pattern CSRF_PATTERN =
            Pattern.compile("name=\"csrf_token\"\\s+value=\"([^\"]+)\"");

    private Connection appConnection;
    private String tempUsername;
    private String tempEmail;

    private record HttpResult(int status, String contentType, String body, JsonObject json) {
    }

    private record SeededUser(int userId, int alphaId, int betaId) {
    }

    @AfterEach
    void tearDown() throws SQLException {
        if (appConnection == null || appConnection.isClosed()) {
            return;
        }

        try {
            if (tempUsername != null) {
                try (PreparedStatement ps = appConnection.prepareStatement("DELETE FROM users WHERE username = ?")) {
                    ps.setString(1, tempUsername);
                    ps.executeUpdate();
                }
            }
            if (tempEmail != null) {
                try (PreparedStatement ps = appConnection.prepareStatement(
                        "DELETE FROM login_attempts WHERE email = ? OR email = ?")) {
                    ps.setString(1, tempEmail);
                    ps.setString(2, tempUsername);
                    ps.executeUpdate();
                }
            }
        } finally {
            appConnection.close();
        }
    }

    private HttpClient createClient(boolean withCookies) {
        HttpClient.Builder builder = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(10));
        if (withCookies) {
            builder.cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL));
        }
        return builder.build();
    }

    private HttpResult httpRequest(
            HttpClient client,
            String method,
            String path,
            Map<String, Object> jsonBody,
            Map<String, String> formBody
    ) throws IOException, InterruptedException {
        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(URI.create(TestConfig.BASE_URL + path))
                .timeout(Duration.ofSeconds(10));

        if (jsonBody != null) {
            req.header("Content-Type", "application/json");
            req.method(method, HttpRequest.BodyPublishers.ofString(GSON.toJson(jsonBody), StandardCharsets.UTF_8));
        } else if (formBody != null) {
            req.header("Content-Type", "application/x-www-form-urlencoded");
            req.method(method, HttpRequest.BodyPublishers.ofString(encodeForm(formBody), StandardCharsets.UTF_8));
        } else {
            req.method(method, HttpRequest.BodyPublishers.noBody());
        }

        HttpResponse<String> response = client.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        String contentType = response.headers().firstValue("Content-Type").orElse("");
        String body = response.body();
        JsonObject json = null;
        if (body != null && body.trim().startsWith("{")) {
            json = JsonParser.parseString(body).getAsJsonObject();
        }
        return new HttpResult(response.statusCode(), contentType, body, json);
    }

    private static String encodeForm(Map<String, String> params) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (!sb.isEmpty()) {
                sb.append('&');
            }
            sb.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8));
            sb.append('=');
            sb.append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
        }
        return sb.toString();
    }

    private static String extractCsrfToken(String html) {
        Matcher matcher = CSRF_PATTERN.matcher(html);
        assertTrue(matcher.find(), "Expected CSRF hidden input in HTML form");
        return matcher.group(1)
                .replace("&quot;", "\"")
                .replace("&#039;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&");
    }

    private SeededUser createAuthenticatedTempUserWithSnippets(HttpClient client)
            throws IOException, InterruptedException, SQLException {
        appConnection = TestConfig.getAppConnection();

        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        tempUsername = "svt_api_test_" + suffix;
        tempEmail = tempUsername + "@example.com";
        String password = "ApiPass123!";

        // 1. Register temp user via real PHP signup form
        HttpResult signupPage = httpRequest(client, "GET", "/public/signup.php", null, null);
        assertEquals(200, signupPage.status());
        String signupCsrf = extractCsrfToken(signupPage.body());

        Map<String, String> signupForm = new LinkedHashMap<>();
        signupForm.put("csrf_token", signupCsrf);
        signupForm.put("username", tempUsername);
        signupForm.put("email", tempEmail);
        signupForm.put("password", password);
        signupForm.put("confirm_password", password);
        HttpResult signupPost = httpRequest(client, "POST", "/public/signup.php", null, signupForm);
        assertEquals(302, signupPost.status(), "Expected redirect after signup");

        // 2. Log in via real PHP login form
        HttpResult loginPage = httpRequest(client, "GET", "/public/login.php", null, null);
        assertEquals(200, loginPage.status());
        String loginCsrf = extractCsrfToken(loginPage.body());

        Map<String, String> loginForm = new LinkedHashMap<>();
        loginForm.put("csrf_token", loginCsrf);
        loginForm.put("identifier", tempUsername);
        loginForm.put("password", password);
        HttpResult loginPost = httpRequest(client, "POST", "/public/login.php", null, loginForm);
        assertEquals(302, loginPost.status(), "Expected redirect after login");

        // 3. Seed two snippets via real PHP snippet_form.php
        createSnippetViaForm(client, "Alpha PHP Snippet", "Test alpha desc", "echo \"alpha\";", "php", "api, test");
        createSnippetViaForm(client, "Beta JS Snippet", "Test beta desc", "console.log(\"beta\");", "javascript", "frontend");

        int userId = querySingleInt("SELECT id FROM users WHERE username = ? LIMIT 1", tempUsername);
        int alphaId = querySingleInt(
                "SELECT id FROM snippets WHERE user_id = ? AND title = ? LIMIT 1",
                userId,
                "Alpha PHP Snippet"
        );
        int betaId = querySingleInt(
                "SELECT id FROM snippets WHERE user_id = ? AND title = ? LIMIT 1",
                userId,
                "Beta JS Snippet"
        );

        return new SeededUser(userId, alphaId, betaId);
    }

    private void createSnippetViaForm(
            HttpClient client,
            String title,
            String description,
            String code,
            String language,
            String tags
    ) throws IOException, InterruptedException {
        HttpResult formPage = httpRequest(client, "GET", "/public/snippet_form.php", null, null);
        assertEquals(200, formPage.status());
        String csrf = extractCsrfToken(formPage.body());

        Map<String, String> form = new LinkedHashMap<>();
        form.put("csrf_token", csrf);
        form.put("title", title);
        form.put("language", language);
        form.put("description", description);
        form.put("tags", tags);
        form.put("code", code);

        HttpResult post = httpRequest(client, "POST", "/public/snippet_form.php", null, form);
        assertEquals(302, post.status(), "Expected redirect after creating snippet");
    }

    private int querySingleInt(String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = appConnection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                if (params[i] instanceof Integer n) {
                    ps.setInt(i + 1, n);
                } else {
                    ps.setString(i + 1, String.valueOf(params[i]));
                }
            }
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                return rs.getInt(1);
            }
        }
    }

    // =========================================================================
    // Unauthenticated & Error-Handling HTTP Tests
    // =========================================================================

    @Test
    void testGetSnippetsApiRequiresAuthentication() throws IOException, InterruptedException {
        HttpClient client = createClient(false);
        HttpResult res = httpRequest(client, "GET", "/api/snippets.php", null, null);

        assertEquals(401, res.status());
        assertTrue(res.contentType().contains("application/json"));
        assertNotNull(res.json());
        assertFalse(res.json().get("success").getAsBoolean());
    }

    @Test
    void testDeleteSnippetEndpointRequiresAuthentication() throws IOException, InterruptedException {
        HttpClient client = createClient(false);
        HttpResult res = httpRequest(client, "POST", "/public/delete_snippet.php", Map.of("id", 1), null);

        assertEquals(401, res.status());
        assertTrue(res.contentType().contains("application/json"));
        assertNotNull(res.json());
        assertFalse(res.json().get("success").getAsBoolean());
    }

    @Test
    void testToggleThemeEndpointWorksForGuestUsers() throws IOException, InterruptedException {
        HttpClient client = createClient(false);

        HttpResult dark = httpRequest(client, "POST", "/public/toggle_theme.php", Map.of("dark_mode", 1), null);
        assertEquals(200, dark.status());
        assertTrue(dark.contentType().contains("application/json"));
        assertTrue(dark.json().get("success").getAsBoolean());
        assertTrue(dark.json().get("is_guest").getAsBoolean());
        assertEquals(1, dark.json().get("dark_mode").getAsInt());

        HttpResult light = httpRequest(client, "POST", "/public/toggle_theme.php", Map.of("dark_mode", 0), null);
        assertEquals(200, light.status());
        assertTrue(light.json().get("success").getAsBoolean());
        assertTrue(light.json().get("is_guest").getAsBoolean());
        assertEquals(0, light.json().get("dark_mode").getAsInt());
    }

    @Test
    void testNotFoundPageReturns404Status() throws IOException, InterruptedException {
        HttpClient client = createClient(false);
        HttpResult res = httpRequest(client, "GET", "/public/404.php", null, null);

        assertEquals(404, res.status());
        assertTrue(res.body().contains("Page Not Found"));
    }

    @Test
    void testSharePageShowsUnavailableMessageForFakeToken() throws IOException, InterruptedException {
        HttpClient client = createClient(false);
        HttpResult res = httpRequest(client, "GET", "/public/share.php?token=nonexistent_svt_token_999", null, null);

        assertEquals(200, res.status());
        assertTrue(res.body().contains("Snippet Unavailable"));
    }

    // =========================================================================
    // Authenticated API Contract, Filtering, Clamping & Error Tests
    // =========================================================================

    @Test
    void testAuthenticatedApiSnippetsListFilterAndBoundsClamping()
            throws IOException, InterruptedException, SQLException {
        HttpClient client = createClient(true);
        createAuthenticatedTempUserWithSnippets(client);

        HttpResult all = httpRequest(client, "GET", "/api/snippets.php", null, null);
        assertEquals(200, all.status());
        assertTrue(all.contentType().contains("application/json"));
        assertTrue(all.json().get("success").getAsBoolean());
        assertEquals(2, all.json().get("total").getAsInt());
        assertEquals(1, all.json().get("page").getAsInt());
        assertEquals(1, all.json().get("totalPages").getAsInt());
        JsonArray allSnippets = all.json().getAsJsonArray("snippets");
        assertEquals(2, allSnippets.size());

        // Filtered query with out-of-bounds page=0 and limit=999
        HttpResult filtered = httpRequest(
                client,
                "GET",
                "/api/snippets.php?search=Alpha&language=php&tag=api&page=0&limit=999",
                null,
                null
        );
        assertEquals(200, filtered.status());
        assertTrue(filtered.json().get("success").getAsBoolean());
        assertEquals(1, filtered.json().get("total").getAsInt());
        assertEquals(1, filtered.json().get("page").getAsInt());
        assertEquals(
                "Alpha PHP Snippet",
                filtered.json().getAsJsonArray("snippets").get(0).getAsJsonObject().get("title").getAsString()
        );
    }

    @Test
    void testDeleteSnippetEndpointMethodValidationBadIdAndSuccess()
            throws IOException, InterruptedException, SQLException {
        HttpClient client = createClient(true);
        SeededUser seeded = createAuthenticatedTempUserWithSnippets(client);

        HttpResult wrongMethod = httpRequest(client, "GET", "/public/delete_snippet.php", null, null);
        assertEquals(405, wrongMethod.status());
        assertFalse(wrongMethod.json().get("success").getAsBoolean());

        HttpResult badId = httpRequest(client, "POST", "/public/delete_snippet.php", Map.of("id", 0), null);
        assertEquals(400, badId.status());
        assertFalse(badId.json().get("success").getAsBoolean());

        HttpResult ok = httpRequest(client, "POST", "/public/delete_snippet.php", Map.of("id", seeded.alphaId()), null);
        assertEquals(200, ok.status());
        assertTrue(ok.json().get("success").getAsBoolean());

        HttpResult after = httpRequest(client, "GET", "/api/snippets.php", null, null);
        assertEquals(1, after.json().get("total").getAsInt());
    }

    @Test
    void testToggleThemeEndpointPersistsForAuthenticatedUser()
            throws IOException, InterruptedException, SQLException {
        HttpClient client = createClient(true);
        createAuthenticatedTempUserWithSnippets(client);

        HttpResult res = httpRequest(client, "POST", "/public/toggle_theme.php", Map.of("dark_mode", 1), null);
        assertEquals(200, res.status());
        assertTrue(res.json().get("success").getAsBoolean());
        assertEquals(1, res.json().get("dark_mode").getAsInt());
        assertFalse(res.json().has("is_guest"));
    }
}

