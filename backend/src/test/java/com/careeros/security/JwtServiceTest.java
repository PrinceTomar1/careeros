package com.careeros.security;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private static final String SECRET = "test-secret-that-is-at-least-32-bytes-long!!";

    @Test
    void tokenRoundTripsUserIdAndEmail() {
        JwtService jwt = new JwtService(SECRET, 60);
        UUID id = UUID.randomUUID();

        String token = jwt.generateToken(id, "jane@example.com");

        assertThat(jwt.isTokenValid(token)).isTrue();
        assertThat(jwt.extractUserId(token)).isEqualTo(id);
        assertThat(jwt.extractEmail(token)).isEqualTo("jane@example.com");
    }

    @Test
    void expiredTokenIsInvalid() {
        JwtService jwt = new JwtService(SECRET, -1);

        assertThat(jwt.isTokenValid(jwt.generateToken(UUID.randomUUID(), "a@b.com"))).isFalse();
    }

    @Test
    void tokenSignedWithDifferentSecretIsInvalid() {
        JwtService other = new JwtService("a-completely-different-secret-of-32-bytes+", 60);
        String forged = other.generateToken(UUID.randomUUID(), "a@b.com");

        assertThat(new JwtService(SECRET, 60).isTokenValid(forged)).isFalse();
    }

    @Test
    void tamperedOrGarbageTokenIsInvalid() {
        JwtService jwt = new JwtService(SECRET, 60);
        String token = jwt.generateToken(UUID.randomUUID(), "a@b.com");
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("A") ? "BB" : "AA");

        assertThat(jwt.isTokenValid(tampered)).isFalse();
        assertThat(jwt.isTokenValid("not-a-jwt")).isFalse();
    }
}
