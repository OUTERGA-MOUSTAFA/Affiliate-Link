package com.affiliateLink.profile.internal.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

import org.springframework.stereotype.Service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;
import com.affiliateLink.profile.internal.entity.Profile;
import com.affiliateLink.profile.internal.entity.ProfileStatus;
import com.affiliateLink.profile.internal.entity.RefreshToken;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import com.affiliateLink.profile.internal.repository.RefreshTokenRepository;

@Service
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();// générateur dyale numbers cryptographique

    private final RefreshTokenRepository refreshTokenRepository;
    private final ProfileRepository profileRepository;
    private final Duration refreshExpiration;

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    RefreshTokenService(RefreshTokenRepository refreshTokenRepository,
            ProfileRepository profileRepository,
            JwtProperties properties) {
        this.refreshExpiration = properties.refreshExpiration();
        this.refreshTokenRepository = refreshTokenRepository;
        this.profileRepository = profileRepository;
    }

    /**
     * Crée un refresh token pour le profil et renvoie sa valeur EN CLAIR.
     * Seul le hash est enregistré : la valeur en clair n'existe que dans la
     * réponse.
     */
    // String create(Long profileId) {
    // byte[] bytes = new byte[32]; // 256 bits d'aléa
    // RANDOM.nextBytes(bytes);
    // String rawToken =
    // Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

    // Profile profile = profileRepository.getReferenceById(profileId); // pas de
    // SELECT
    // refreshTokenRepository.save(new RefreshToken(profile, hash(rawToken),
    // Instant.now().plus(refreshExpiration)));
    // return rawToken;
    // }

    static String hash(String rawToken) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha256.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e); // impossible sur une JVM standard
        }
    }

    /**
     * Résultat d'une rotation : le profil (pour le nouvel access token) et le
     * nouveau refresh token en clair.
     */
    record Rotation(ProfilePrincipal principal, String refreshToken) {
    }

    /**
     * Crée un refresh token pour le profil et renvoie sa valeur EN CLAIR.
     * Seul le hash est enregistré : la valeur en clair n'existe que dans la
     * réponse.
     */
    @Transactional
    String create(Long profileId) {// token nouvaux f login:> AuthService.login
        // issue : rotate function li f Type Rotation a profile, et create(id) pour
        // login donc les deux utilisé méme issue
        return issue(profileRepository.getReferenceById(profileId)); // pas de SELECT
    }

    /**
     * Vérifie le token, le révoque et en émet un nouveau (rotation).
     *
     * noRollbackFor : إلى تلاح هاد الخطأ بالضبط (InvalidRefreshTokenException)، ما
     * ديرش Rollback. اعتبر المعاملة ناجحة ودير Commit لجميع التعديلات اللي تدارو
     * قبل ما يتلاح الخطأ، ومن بعد رمي الخطأ للـ Controller باش يجاوب المستخدم.
     * PUIS lève l'exception. Sans noRollbackFor, l'exception annulerait la
     * transaction
     * et la révocation ne serait jamais enregistrée.
     */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    Rotation rotate(String rawToken) {// khas irje3 AuthService bash i9ad access token jdid b
                                      // jwtService.generateAccessToken + refresh token
        RefreshToken current = verify(rawToken);
        current.revoke(); // usage unique revoked = true

        Profile profile = current.getProfile();
        return new Rotation(ProfilePrincipal.from(profile), issue(profile));
    }

    /**
     * Renvoie le token s'il est utilisable, sinon lève
     * InvalidRefreshTokenException.
     * Ordre des contrôles : existence, révocation (réutilisation), expiration,
     * statut du profil.
     */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class) //
    RefreshToken verify(String rawToken) {// check exist? revok? expira? profile ACTIVE؟
        RefreshToken token = refreshTokenRepository.findByTokenHash(hash(rawToken))
                .orElseThrow(() -> new InvalidRefreshTokenException("Refresh token inconnu"));
        Profile profile = token.getProfile();

        if (token.isRevoked()) {
            // Un token déjà utilisé revient : il a probablement été volé. On coupe toute la
            // famille.
            int revoked = refreshTokenRepository.revokeAllByProfileId(profile.getId());
            // log.warn("Refresh token reuse detected: profileId={}, {} token(s) revoked", profile.getId(), revoked);
            log.atWarn()
                    .setMessage("Refresh token reuse detected: profileId={}, {} token(s) revoked")
                    .addArgument(profile.getId())
                    .addArgument(revoked)
                    .addKeyValue("event", "refresh_token.reutilise")
                    .addKeyValue("profileId", profile.getId())
                    .addKeyValue("tokensRevoques", revoked)
                    .log();
            throw new InvalidRefreshTokenException("Refresh token révoqué");
        }
        if (token.isExpired(Instant.now())) {
            throw new InvalidRefreshTokenException("Refresh token expiré");
        }
        if (profile.getStatus() != ProfileStatus.ACTIVE) {
            throw new InvalidRefreshTokenException("Profil non actif");
        }
        return token;
    }

    /**
     * Déconnexion : révoque le refresh token s'il appartient au profil connecté.
     *
     * Idempotent et silencieux : un token inconnu, déjà révoqué ou appartenant à un
     * autre
     * profil ne lève pas d'erreur (répondre 403 révélerait qu'il existe). Pas de
     * verify() :
     * l'utilisateur veut sortir, on ne déclenche pas la révocation de toute la
     * famille.
     */
    @Transactional
    void revoke(String rawToken, Long currentProfileId) {
        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash(hash(rawToken));
        if (found.isEmpty()) {
            return; // déjà purgé ou inventé : rien à révoquer
        }

        RefreshToken token = found.get();
        if (!token.getProfile().getId().equals(currentProfileId)) {
            // log.warn("Logout refused: refresh token not owned by profileId={}", currentProfileId);
            log.atWarn()
                    .setMessage("Logout refused: refresh token not owned by profileId={}")
                    .addArgument(currentProfileId)
                    .addKeyValue("event", "logout.refuse")
                    .addKeyValue("raison", "TOKEN_AUTRE_PROFIL")
                    .addKeyValue("profileId", currentProfileId)
                    .log();
            return;
        }
        token.revoke(); // enregistré au commit (dirty checking)
    }

    /**
     * Déconnexion partout : révoque tous les refresh tokens du profil. Renvoie le
     * nombre révoqué.
     */
    @Transactional
    public int revokeAll(Long profileId) {// logout men toutes  les appareil
        return refreshTokenRepository.revokeAllByProfileId(profileId);
    }

    private String issue(Profile profile) {// create token
        byte[] bytes = new byte[32]; // 256 bits d'aléa
        RANDOM.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        refreshTokenRepository.save(new RefreshToken(profile, hash(rawToken), Instant.now().plus(refreshExpiration)));
        return rawToken;
    }

}