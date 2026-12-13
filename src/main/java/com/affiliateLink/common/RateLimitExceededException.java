package com.affiliateLink.common;

/**
 * Trop de requêtes : 429 avec l'en-tête Retry-After (GlobalExceptionHandler).
 * Dans common : le gestionnaire d'erreurs ne peut pas dépendre de l'intérieur d'un module.
 */
public class RateLimitExceededException extends RuntimeException {

    private final long retryAfterSeconds;

    public RateLimitExceededException(long retryAfterSeconds) {
        super("Trop de requêtes : réessayez dans " + retryAfterSeconds + " s");
        if (retryAfterSeconds < 1) {
            throw new IllegalArgumentException("Retry-After doit valoir au moins 1 seconde");
        }
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}