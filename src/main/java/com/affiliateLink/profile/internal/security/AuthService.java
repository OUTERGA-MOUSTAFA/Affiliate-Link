package com.affiliateLink.profile.internal.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.internal.dto.AuthResponse;
import com.affiliateLink.profile.internal.dto.LoginRequest;
import com.affiliateLink.profile.internal.dto.RefreshRequest;

import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    AuthService(AuthenticationManager authenticationManager,
            JwtService jwtService,
            RefreshTokenService refreshTokenService) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
    }

    /**
     * Lève BadCredentialsException (401), DisabledException ou LockedException
     * (403) :
     * elles sont traduites en ProblemDetail par le GlobalExceptionHandler.
     */
    @Transactional
    public AuthResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(request.email(), request.password()));

        ProfilePrincipal principal = (ProfilePrincipal) authentication.getPrincipal();

        String accessToken = jwtService.generateAccessToken(principal);
        String refreshToken = refreshTokenService.create(principal.getId());

        // log.info("Login succeeded: profileId={}", principal.getId()); // id seulement (loi 09-08)
        log.atInfo()
                .setMessage("Login succeeded: profileId={}")
                .addArgument(principal.getId())
                .addKeyValue("event", "login.reussi")
                .addKeyValue("profileId", principal.getId())
                .log(); // id seulement (loi 09-08)
        return AuthResponse.bearer(accessToken, refreshToken, jwtService.getAccessExpiration());
    }

    // الـ noRollbackFor كيخدم غير فالـ méthode اللي عليها. الـ transaction اللي برا
    // عندها القاعدة ديالها. بلا @Transactional على refresh، الـ transaction الوحيدة
    // هي ديال rotate، والإلغاء الجماعي كيتسجل.
    public AuthResponse refresh(RefreshRequest request) {
        RefreshTokenService.Rotation rotation = refreshTokenService.rotate(request.refreshToken());

        String accessToken = jwtService.generateAccessToken(rotation.principal());

        // log.info("Session renewed: profileId={}", rotation.principal().getId());
        log.atInfo()
                .setMessage("Session renewed: profileId={}")
                .addArgument(rotation.principal().getId())
                .addKeyValue("event", "session.renouvelee")
                .addKeyValue("profileId", rotation.principal().getId())
                .log();
        return AuthResponse.bearer(accessToken, rotation.refreshToken(), jwtService.getAccessExpiration());
    }

    /**
     * Révoque le refresh token du profil connecté. L'access token expire seul (≤ 15
     * min).
     */
    public void logout(RefreshRequest request, CurrentProfile current) {
        refreshTokenService.revoke(request.refreshToken(), current.id());
        // log.info("Logout: profileId={}", current.id());
        log.atInfo()
                .setMessage("Logout: profileId={}")
                .addArgument(current.id())
                .addKeyValue("event", "logout")
                .addKeyValue("profileId", current.id())
                .log();
    }

    /** Révoque les refresh tokens de tous les appareils du profil connecté. */
    public void logoutAll(CurrentProfile current) {
        int revoked = refreshTokenService.revokeAll(current.id());
        // log.info("Logout everywhere: profileId={}, {} token(s) revoked", current.id(), revoked);
        log.atInfo()
                .setMessage("Logout everywhere: profileId={}, {} token(s) revoked")
                .addArgument(current.id())
                .addArgument(revoked)
                .addKeyValue("event", "logout.partout")
                .addKeyValue("profileId", current.id())
                .addKeyValue("tokensRevoques", revoked)
                .log();
    }
}