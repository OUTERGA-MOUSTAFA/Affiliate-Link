package com.affiliateLink.profile.internal.security;



import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.stereotype.Service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
@Service 
public class JwtService {
    
    static final String ROLE_CLAIM = "role";

    private final SecretKey key;
    private final Duration accessExpiration;

    JwtService(JwtProperties properties) {
        // Lève WeakKeyException si la clé fait moins de 256 bits :
        // l'application ne démarre pas avec une clé faible.
        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(properties.secret()));
        this.accessExpiration = properties.accessExpiration();
    }

    /**
     * Access token signé : sub = id du profil, role, iat, exp.
     * Aucune donnée personnelle : le payload est lisible sans la clé.
     */
    String generateAccessToken(ProfilePrincipal principal) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(principal.getId()))
                .claim(ROLE_CLAIM, principal.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessExpiration)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /** Utilisé par AuthResponse pour "expiresIn" (en secondes). */
    Duration getAccessExpiration() {
        return accessExpiration;
    }
}
