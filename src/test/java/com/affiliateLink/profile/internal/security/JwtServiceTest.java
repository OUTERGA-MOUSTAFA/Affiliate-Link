package com.affiliateLink.profile.internal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.affiliateLink.profile.internal.entity.Advertiser;

import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.Role;
import io.jsonwebtoken.JwtException;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;

class JwtServiceTest {

    private static final String SECRET = "dGVzdC1zZWNyZXQtYWZmaWxpYXRlbGluay0yNTZiaXRzIQ==";
    private static final SecretKey KEY = Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET));

    private final JwtService jwtService = new JwtService(
            new JwtProperties(SECRET, Duration.ofMinutes(15), Duration.ofDays(7)));

    private ProfilePrincipal advertiserPrincipal() {
        Advertiser advertiser = new Advertiser("acme@mail.com", "$2a$10$hash", "Acme", "Tech", "https://acme.com");
        ReflectionTestUtils.setField(advertiser, "id", 7L); // pas de setter : l'id vient normalement de la base
        return ProfilePrincipal.from(advertiser);
    }

    private Jws<Claims> parse(String token) {
        return Jwts.parser().verifyWith(KEY).build().parseSignedClaims(token);
    }

    @Test
    void theTokenCarriesTheProfileIdAndRole() {
        Claims claims = parse(jwtService.generateAccessToken(advertiserPrincipal())).getPayload();

        assertThat(claims.getSubject()).isEqualTo("7");
        assertThat(claims.get(JwtService.ROLE_CLAIM, String.class)).isEqualTo("ADVERTISER");
    }

    @Test
    void theTokenExpiresFifteenMinutesAfterIssue() {
        Claims claims = parse(jwtService.generateAccessToken(advertiserPrincipal())).getPayload();

        long lifetimeMs = claims.getExpiration().getTime() - claims.getIssuedAt().getTime();
        assertThat(Duration.ofMillis(lifetimeMs)).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void theTokenIsSignedWithHs256() {
        assertThat(parse(jwtService.generateAccessToken(advertiserPrincipal())).getHeader().getAlgorithm())
                .isEqualTo("HS256");
    }

    @Test
    void thePayloadContainsNoPersonalData() {
        String token = jwtService.generateAccessToken(advertiserPrincipal());
        String payload = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]), StandardCharsets.UTF_8);

        assertThat(payload).doesNotContain("acme@mail.com").doesNotContain("$2a$");
    }

    @Test
    void aKeyShorterThan256BitsIsRefused() {
        assertThatThrownBy(
                () -> new JwtService(new JwtProperties("dHJvcC1jb3VydA==", Duration.ofMinutes(15), Duration.ofDays(7))))
                .isInstanceOf(WeakKeyException.class);
    }

    @Test
    void aValidTokenGivesBackTheProfileIdAndRole() {
        String token = jwtService.generateAccessToken(advertiserPrincipal());

        assertThat(jwtService.parseAccessToken(token)).isEqualTo(new CurrentProfile(7L, Role.ADVERTISER));
    }

    @Test
    void anExpiredTokenIsRefused() {
        JwtService expiredIssuer = new JwtService(
                new JwtProperties(SECRET, Duration.ofSeconds(-1), Duration.ofDays(7))); // exp déjà passé
        String token = expiredIssuer.generateAccessToken(advertiserPrincipal());

        assertThatThrownBy(() -> jwtService.parseAccessToken(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void aTokenSignedWithAnotherKeyIsRefused() {
        String otherSecret = "YW5vdGhlci1zZWNyZXQtYWZmaWxpYXRlbGluay0yNTY="; // 256 bits, autre clé
        JwtService otherIssuer = new JwtService(
                new JwtProperties(otherSecret, Duration.ofMinutes(15), Duration.ofDays(7)));
        String token = otherIssuer.generateAccessToken(advertiserPrincipal());

        assertThatThrownBy(() -> jwtService.parseAccessToken(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void anUnsignedTokenIsRefused() {
        // Attaque "alg: none" : même contenu, sans signature
        String unsigned = Jwts.builder().subject("7").claim(JwtService.ROLE_CLAIM, "ADMIN").compact();

        assertThatThrownBy(() -> jwtService.parseAccessToken(unsigned)).isInstanceOf(JwtException.class);
    } 

    @Test
    void aMalformedTokenIsRefused() {
        assertThatThrownBy(() -> jwtService.parseAccessToken("pas-un-jwt")).isInstanceOf(JwtException.class);
    }
}