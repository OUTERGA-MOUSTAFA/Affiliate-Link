package com.affiliateLink.profile.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import com.affiliateLink.PostgresTestConfiguration;
import com.affiliateLink.profile.internal.entity.Advertiser;
import com.affiliateLink.profile.internal.entity.RefreshToken;

import jakarta.persistence.EntityManager;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestConfiguration.class)
class RefreshTokenRepositoryIT {

    @Autowired RefreshTokenRepository refreshTokenRepository;
    @Autowired AdvertiserRepository advertiserRepository;
    @Autowired EntityManager em;

    private RefreshToken token(Advertiser owner, String hashSuffix, Duration expiresIn) {
        String hash = "a".repeat(63) + hashSuffix;     // 64 caractères, unique par token
        return refreshTokenRepository.save(new RefreshToken(owner, hash, Instant.now().plus(expiresIn)));
    }

    @Test
    void onlyExpiredTokensAreDeletedAndRevokedOnesAreKeptUntilTheyExpire() {
        Advertiser owner = advertiserRepository.save(
                new Advertiser("acme@mail.com", "$2a$10$hash", "Acme", "Tech", "https://acme.com"));
        token(owner, "1", Duration.ofHours(-1));                 // expiré → supprimé
        RefreshToken valid = token(owner, "2", Duration.ofDays(7));
        RefreshToken revoked = token(owner, "3", Duration.ofDays(7));
        revoked.revoke();                                        // révoqué mais pas expiré → gardé
        em.flush();

        int deleted = refreshTokenRepository.deleteExpiredBefore(Instant.now());
        em.clear();

        assertThat(deleted).isEqualTo(1);
        assertThat(refreshTokenRepository.findAll())
                .extracting(RefreshToken::getId)
                .containsExactlyInAnyOrder(valid.getId(), revoked.getId());
    }
}
