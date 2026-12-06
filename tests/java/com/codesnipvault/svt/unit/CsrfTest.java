package com.codesnipvault.svt.unit;

import com.codesnipvault.svt.support.CsrfValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CsrfTest {

    private Map<String, String> session;

    @BeforeEach
    void setUp() {
        session = new HashMap<>();
    }

    @Test
    void testGetTokenGeneratesSixtyFourHexCharsAndPersistsInSession() {
        String token1 = CsrfValidator.getToken(session);
        String token2 = CsrfValidator.getToken(session);

        assertEquals(64, token1.length());
        assertTrue(token1.matches("^[a-f0-9]{64}$"));
        assertEquals(token1, token2);
        assertEquals(token1, session.get("csrf_token"));
    }

    @Test
    void testFieldOutputsHiddenInputWithEscapedToken() {
        String token = CsrfValidator.getToken(session);
        String html = CsrfValidator.field(session);

        assertEquals("<input type=\"hidden\" name=\"csrf_token\" value=\"" + token + "\">", html);
    }

    @Test
    void testValidateReturnsTrueForMatchingSessionToken() {
        String token = CsrfValidator.getToken(session);

        assertTrue(CsrfValidator.validate(session, token));
    }

    @ParameterizedTest(name = "[{index}] hasSessionToken={0}, submittedToken={1}")
    @MethodSource("invalidTokensProvider")
    void testValidateRejectsInvalidOrMissingTokens(boolean hasSessionToken, String submittedToken) {
        if (hasSessionToken) {
            CsrfValidator.getToken(session);
        } else {
            session.remove("csrf_token");
        }

        assertFalse(CsrfValidator.validate(session, submittedToken));
    }

    static Stream<Arguments> invalidTokensProvider() {
        return Stream.of(
                Arguments.of(true, ""),
                Arguments.of(true, null),
                Arguments.of(true, "a".repeat(64)),
                Arguments.of(true, "abc123"),
                Arguments.of(false, "a".repeat(64)),
                Arguments.of(false, "")
        );
    }
}

