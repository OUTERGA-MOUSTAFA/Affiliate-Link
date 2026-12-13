package com.affiliateLink.affiliate.internal.ratelimit;

import java.time.Duration;
import java.util.Objects;

/** Réponse du compteur : acceptée, ou refusée avec le délai avant la prochaine fenêtre (Retry-After). */
public record RateLimitDecision(boolean allowed, Duration retryAfter) {

    private static final RateLimitDecision ALLOWED = new RateLimitDecision(true, Duration.ZERO);

    public static RateLimitDecision allow() {
        return ALLOWED;
    }

    public static RateLimitDecision reject(Duration retryAfter) {
        return new RateLimitDecision(false, Objects.requireNonNull(retryAfter, "retryAfter"));
    }

    /** En secondes entières, arrondi au-dessus et au moins 1 : format de l'en-tête Retry-After. */
    public long retryAfterSeconds() {
        long seconds = retryAfter.toSeconds() + (retryAfter.toNanosPart() > 0 ? 1 : 0);
        return Math.max(seconds, 1);
    }
}