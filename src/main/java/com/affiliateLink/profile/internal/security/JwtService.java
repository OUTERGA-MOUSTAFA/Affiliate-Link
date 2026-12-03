package com.affiliateLink.profile.internal.security;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.stereotype.Service;
import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

@Service
public class JwtService {

    static final String ROLE_CLAIM = "role";

    private final SecretKey key;
    private final Duration accessExpiration;

    private final JwtParser parser;

    JwtService(JwtProperties properties) {
        // Lève WeakKeyException si la clé fait moins de 256 bits :
        // l'application ne démarre pas avec une clé faible.
        this.key  = Keys.hmacShaKeyFor(Decoders.BASE64.decode(properties.secret()));
        this.accessExpiration = properties.accessExpiration();

        // Construit une seule fois : n'accepte que des tokens signés avec NOTRE clé
        // (HMAC)
        this.parser = Jwts.parser().verifyWith(key).build();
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

    /**
     * Vérifie la signature et l'expiration, puis lit sub et role.
     *
     * @throws JwtException             token malformé, signature invalide, expiré
     *                                  ou non signé
     * @throws IllegalArgumentException sub ou role absent ou invalide
     */
    CurrentProfile parseAccessToken(String token) {
        Claims claims = parser.parseSignedClaims(token).getPayload();

        Long id = Long.valueOf(claims.getSubject());
        Role role = Role.valueOf(claims.get(ROLE_CLAIM, String.class));
        return new CurrentProfile(id, role);
    }
}
