package com.affiliateLink.profile.internal.security;

import org.springframework.security.core.AuthenticationException;

/**
 * Refresh token inconnu, révoqué, expiré, ou profil plus actif.
 * Hérite d'AuthenticationException : le GlobalExceptionHandler la traduit déjà en 401,
 * sans que le module common ait à connaître cette classe.
 * Le message ne contient jamais le token.
 */
class InvalidRefreshTokenException extends AuthenticationException {

    InvalidRefreshTokenException(String message) {
        super(message);
    }
}