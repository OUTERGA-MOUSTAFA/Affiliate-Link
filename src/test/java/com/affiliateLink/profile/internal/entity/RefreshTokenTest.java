package com.affiliateLink.profile.internal.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class RefreshTokenTest {

    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");

    private RefreshToken tokenExpiringIn(Duration duration) {
        Advertiser owner = new Advertiser("acme@mail.com", "$2a$10$hash", "Acme", "Tech", "https://acme.com");
        return new RefreshToken(owner, "a".repeat(64), NOW.plus(duration));
    }

    @Test
    void aFreshTokenIsUsable() {
        assertThat(tokenExpiringIn(Duration.ofDays(7)).isUsable(NOW)).isTrue();
    }

    @Test
    void aTokenIsNoLongerUsableOnceExpired() {
        RefreshToken token = tokenExpiringIn(Duration.ofDays(7));

        assertThat(token.isUsable(NOW.plus(Duration.ofDays(7)))).isFalse();   // limite exacte
        assertThat(token.isExpired(NOW.plus(Duration.ofDays(8)))).isTrue();
    }

    @Test
    void aRevokedTokenIsNoLongerUsable() {
        RefreshToken token = tokenExpiringIn(Duration.ofDays(7));

        token.revoke();

        assertThat(token.isRevoked()).isTrue();
        assertThat(token.isUsable(NOW)).isFalse();
    }
}