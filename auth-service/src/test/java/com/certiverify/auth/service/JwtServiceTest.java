package com.certiverify.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;

/** Unit tests of JWT generation: claims, expiry and signature protection. */
class JwtServiceTest {

    private static final String SECRET = "UnitTestSecretKeyUnitTestSecretKey123456";

    private static SecretKey key(String secret) {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    private static Claims parse(String token, String secret) {
        return Jwts.parser().verifyWith(key(secret)).build().parseSignedClaims(token).getPayload();
    }

    @Test
    @DisplayName("token carries the subject (email), role, issue time and expiry")
    void generateToken_containsExpectedClaims() {

        JwtService service = new JwtService(SECRET, 60_000);

        Claims claims = parse(service.generateToken("abc@uni.edu", "INSTITUTION"), SECRET);

        assertThat(claims.getSubject()).isEqualTo("abc@uni.edu");
        assertThat(claims.get("role", String.class)).isEqualTo("INSTITUTION");
        assertThat(claims.getIssuedAt()).isBeforeOrEqualTo(new Date());
        assertThat(claims.getExpiration().getTime() - claims.getIssuedAt().getTime())
                .isBetween(59_000L, 61_000L);
    }

    @Test
    @DisplayName("an expired token is rejected with ExpiredJwtException")
    void expiredToken_isRejected() {

        JwtService service = new JwtService(SECRET, -1_000);   // already expired

        String token = service.generateToken("abc@uni.edu", "INSTITUTION");

        assertThatThrownBy(() -> parse(token, SECRET)).isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    @DisplayName("a token signed with another secret is rejected")
    void tokenSignedWithOtherSecret_isRejected() {

        String token = new JwtService("AnotherSecretKeyAnotherSecretKey123456", 60_000)
                .generateToken("abc@uni.edu", "ADMIN");

        assertThatThrownBy(() -> parse(token, SECRET)).isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("changing the payload after signing invalidates the token")
    void tamperedToken_isRejected() {

        String token = new JwtService(SECRET, 60_000).generateToken("abc@uni.edu", "INSTITUTION");
        String[] parts = token.split("\\.");

        // swap in a payload that claims ADMIN, keep the old signature
        String forgedPayload = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"sub\":\"abc@uni.edu\",\"role\":\"ADMIN\",\"exp\":9999999999}"
                        .getBytes(StandardCharsets.UTF_8));
        String forged = parts[0] + "." + forgedPayload + "." + parts[2];

        assertThatThrownBy(() -> parse(forged, SECRET)).isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("a secret shorter than 256 bits is refused at start-up")
    void weakSecret_isRefused() {

        assertThatThrownBy(() -> new JwtService("too-short", 1000))
                .isInstanceOf(WeakKeyException.class);
    }
}
