package com.affiliateLink.profile.internal.security;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.profile.internal.repository.RefreshTokenRepository;

/**
 * Supprime chaque nuit les refresh tokens expirés.
 *
 * Seuls les tokens EXPIRÉS sont supprimés : un token révoqué mais pas encore expiré
 * doit rester en base, sinon sa réutilisation ne serait plus détectée (il serait
 * "inconnu" au lieu de "révoqué") et la famille de tokens ne serait pas révoquée.
 */
@Component
class RefreshTokenPurge {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenPurge.class);

    private final RefreshTokenRepository refreshTokenRepository;

    RefreshTokenPurge(RefreshTokenRepository refreshTokenRepository) {
        this.refreshTokenRepository = refreshTokenRepository;
    }

    // Tous les jours à 03:00 par défaut
    @Scheduled(cron = "${jwt.refresh-purge-cron:0 0 3 * * *}")
    @Transactional
    public void purgeExpired() {
        int deleted = refreshTokenRepository.deleteExpiredBefore(Instant.now());
        // log.info("Expired refresh tokens purged: {}", deleted);   // un nombre, aucune donnée personnelle loi CNDP
        log.atInfo()
                .setMessage("Expired refresh tokens purged: {}")
                .addArgument(deleted)
                .addKeyValue("event", "refresh_tokens.purges")
                .addKeyValue("nombre", deleted)
                .log();   // un nombre, aucune donnée personnelle loi CNDP
    }
}