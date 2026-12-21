package com.affiliateLink.affiliate.internal.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.affiliateLink.affiliate.internal.config.PostbackProperties;
import com.affiliateLink.affiliate.internal.metrics.AffiliateMetrics;

/**
 * Limite des déclarations par advertiser (US7) : fenêtre fixe d'une minute, ouverte par la première
 * déclaration. Une fenêtre par advertiser : une marque qui dépasse ne consomme pas la limite des autres.
 * En mémoire : valable pour une seule instance de l'application.
 */
@Component
public class PostbackRateLimiter {

    static final Duration WINDOW = Duration.ofMinutes(1);
    private static final Logger log = LoggerFactory.getLogger(PostbackRateLimiter.class);

    private final ConcurrentHashMap<Long, Window> windows = new ConcurrentHashMap<>();
    private final int limit;
    private final Clock clock;
    private final AffiliateMetrics metrics;

    public PostbackRateLimiter(PostbackProperties properties, Clock clock, AffiliateMetrics metrics) {
        this.metrics = metrics;
        this.limit = properties.rateLimitPerMinute();
        this.clock = clock;
    }

    /** Compte une déclaration de cet advertiser et dit si elle peut être traitée. */
    public RateLimitDecision tryAcquire(Long advertiserId) {
        Objects.requireNonNull(advertiserId, "advertiserId");
        Instant now = clock.instant();

        // compute est atomique pour cette clé : deux déclarations simultanées de Salma ne lisent jamais le même count
        Window window = windows.compute(advertiserId, (id, current) ->
                (current == null || current.isOver(now)) ? Window.openedAt(now) : current.next(limit));

        if (window.count() <= limit) {
            return RateLimitDecision.allow();
        }
        if (window.count() == limit + 1) {   // un seul log par fenêtre
            // log.warn("Limite de postbacks atteinte pour l'advertiser {} ({} par minute)", advertiserId, limit);
            log.atWarn()// décommente le log
                    .setMessage("Limite de postbacks atteinte pour l'advertiser {} ({} par minute)")
                    .addArgument(advertiserId)
                    .addArgument(limit)
                    .addKeyValue("event", "postback.limite")
                    .addKeyValue("advertiserId", advertiserId)
                    .addKeyValue("limiteParMinute", limit)
                    .log();

           

        }
        metrics.postbackLimite(); // chaque refus 429 compte
        return RateLimitDecision.reject(Duration.between(now, window.end()));
    }

    /** Fenêtre immuable : chaque déclaration produit une nouvelle valeur dans la map. */
    record Window(Instant start, int count) {

        static Window openedAt(Instant now) {
            return new Window(now, 1);
        }

        boolean isOver(Instant now) {
            return !now.isBefore(end());   // à start + 60 s pile, c'est une nouvelle fenêtre
        }

        Instant end() {
            return start.plus(WINDOW);
        }

        /** Au-delà de limit + 1, on n'incrémente plus : le résultat (refus) ne change pas. */
        Window next(int limit) {
            return count > limit ? this : new Window(start, count + 1);
        }
    }
}