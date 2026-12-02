package com.affiliateLink.profile.internal.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

import org.springframework.stereotype.Service;

import com.affiliateLink.profile.internal.entity.Profile;
import com.affiliateLink.profile.internal.entity.RefreshToken;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import com.affiliateLink.profile.internal.repository.RefreshTokenRepository;

@Service
class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();// générateur dyale numbers cryptographique

    private final RefreshTokenRepository refreshTokenRepository;
    private final ProfileRepository profileRepository;
    private final Duration refreshExpiration;

    RefreshTokenService(RefreshTokenRepository refreshTokenRepository,
                        ProfileRepository profileRepository,
                        JwtProperties properties) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.profileRepository = profileRepository;
        this.refreshExpiration = properties.refreshExpiration();
    }

    /**
     * Crée un refresh token pour le profil et renvoie sa valeur EN CLAIR.
     * Seul le hash est enregistré : la valeur en clair n'existe que dans la réponse.
     */
    String create(Long profileId) {
        byte[] bytes = new byte[32];                     // 256 bits d'aléa
        RANDOM.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        Profile profile = profileRepository.getReferenceById(profileId);   // pas de SELECT
        refreshTokenRepository.save(new RefreshToken(profile, hash(rawToken), Instant.now().plus(refreshExpiration)));
        return rawToken;
    }

    static String hash(String rawToken) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");// hadi tool dyale java kat calculé hash
            // HexFormat: transforme hash 32byte l 64 héxa
            return HexFormat.of().formatHex(sha256.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);   // impossible sur une JVM standard
        }
    }
}