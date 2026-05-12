package com.interview.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.assertj.core.api.Assertions.*;

@DisplayName("JwtTokenProvider Tests")
class JwtTokenProviderTest {

    // Base64-encoded 256-bit key (matches application.yml default)
    private static final String SECRET =
            "c2VjcmV0LWtleS1mb3ItZmxhc2hzYWxlLXNlcnZpY2UtbXVzdC1iZS1hdC1sZWFzdC0yNTYtYml0cw==";
    private static final long ACCESS_EXPIRY_MS  = 900_000L;   // 15 min
    private static final long REFRESH_EXPIRY_MS = 604_800_000L; // 7 days

    private JwtTokenProvider jwtTokenProvider;

    @BeforeEach
    void setUp() {
        jwtTokenProvider = new JwtTokenProvider(SECRET, ACCESS_EXPIRY_MS, REFRESH_EXPIRY_MS);
    }

    @Test
    @DisplayName("generateAccessToken: creates a valid, parseable JWT")
    void generateAccessToken_valid() {
        String token = jwtTokenProvider.generateAccessToken(42L, "user@example.com");

        assertThat(token).isNotBlank();
        assertThat(jwtTokenProvider.validateToken(token)).isTrue();
    }

    @Test
    @DisplayName("generateRefreshToken: creates a valid, parseable JWT")
    void generateRefreshToken_valid() {
        String token = jwtTokenProvider.generateRefreshToken(42L, "user@example.com");

        assertThat(token).isNotBlank();
        assertThat(jwtTokenProvider.validateToken(token)).isTrue();
    }

    @Test
    @DisplayName("getUserIdFromToken: extracts the correct userId")
    void getUserIdFromToken() {
        String token = jwtTokenProvider.generateAccessToken(123L, "user@example.com");

        assertThat(jwtTokenProvider.getUserIdFromToken(token)).isEqualTo(123L);
    }

    @Test
    @DisplayName("parseToken: returns claims with correct subject and identifier")
    void parseToken_claims() {
        String token = jwtTokenProvider.generateAccessToken(7L, "test@test.com");
        var claims = jwtTokenProvider.parseToken(token);

        assertThat(claims.getSubject()).isEqualTo("7");
        assertThat(claims.get("identifier", String.class)).isEqualTo("test@test.com");
        assertThat(claims.get("type", String.class)).isEqualTo("access");
    }

    @Test
    @DisplayName("validateToken: returns false for tampered token")
    void validateToken_tampered() {
        String token = jwtTokenProvider.generateAccessToken(1L, "user@example.com");
        String tampered = token.substring(0, token.length() - 5) + "AAAAA";

        assertThat(jwtTokenProvider.validateToken(tampered)).isFalse();
    }

    @Test
    @DisplayName("validateToken: returns false for completely invalid string")
    void validateToken_invalid() {
        assertThat(jwtTokenProvider.validateToken("not.a.jwt")).isFalse();
    }

    @Test
    @DisplayName("validateToken: returns false for empty string")
    void validateToken_empty() {
        assertThat(jwtTokenProvider.validateToken("")).isFalse();
    }

    @Test
    @DisplayName("access token expiry is shorter than refresh token expiry")
    void tokenExpiry_accessShorterThanRefresh() {
        String access  = jwtTokenProvider.generateAccessToken(1L, "user@example.com");
        String refresh = jwtTokenProvider.generateRefreshToken(1L, "user@example.com");

        Date accessExp  = jwtTokenProvider.parseToken(access).getExpiration();
        Date refreshExp = jwtTokenProvider.parseToken(refresh).getExpiration();

        assertThat(accessExp).isBefore(refreshExp);
    }
}
