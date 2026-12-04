package com.affiliateLink.profile.internal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Optional;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.affiliateLink.profile.internal.dto.AuthResponse;
import com.affiliateLink.profile.internal.dto.LoginRequest;
import com.affiliateLink.profile.internal.dto.RefreshRequest;
import com.affiliateLink.profile.internal.entity.Advertiser;
import com.affiliateLink.profile.internal.repository.ProfileRepository;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

/**
 * Teste la vraie chaîne de connexion : ProfileUserDetailsService + BCrypt
 * + DaoAuthenticationProvider + JwtService. Seules la base et la création
 * du refresh token sont simulées.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String SECRET = "dGVzdC1zZWNyZXQtYWZmaWxpYXRlbGluay0yNTZiaXRzIQ==";
    private static final SecretKey KEY = Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET));
    private static final String EMAIL = "acme@mail.com";
    private static final String RAW_PASSWORD = "Password123!";
    private static final PasswordEncoder ENCODER = new BCryptPasswordEncoder();
    private static final String HASH = ENCODER.encode(RAW_PASSWORD);   // calculé une seule fois (BCrypt est lent)

    @Mock ProfileRepository profileRepository;
    @Mock RefreshTokenService refreshTokenService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        // Même assemblage que le bean AuthenticationManager de SecurityConfig
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(new ProfileUserDetailsService(profileRepository));
        provider.setPasswordEncoder(ENCODER);
        JwtService jwtService = new JwtService(new JwtProperties(SECRET, Duration.ofMinutes(15), Duration.ofDays(7)));

        authService = new AuthService(new ProviderManager(provider), jwtService, refreshTokenService);
    }

    private Advertiser advertiser() {
        Advertiser advertiser = new Advertiser(EMAIL, HASH, "Acme", "Tech", "https://acme.com");
        ReflectionTestUtils.setField(advertiser, "id", 7L);
        return advertiser;
    }

    private Advertiser activeAdvertiser() {
        Advertiser advertiser = advertiser();
        advertiser.activate();
        return advertiser;
    }

    @Test
    void validCredentialsReturnASignedAccessTokenAndARefreshToken() {
        when(profileRepository.findByEmail(EMAIL)).thenReturn(Optional.of(activeAdvertiser()));
        when(refreshTokenService.create(7L)).thenReturn("refresh-raw");

        AuthResponse response = authService.login(new LoginRequest(EMAIL, RAW_PASSWORD));

        Claims claims = Jwts.parser().verifyWith(KEY).build()
                .parseSignedClaims(response.accessToken()).getPayload();
        assertThat(claims.getSubject()).isEqualTo("7");
        assertThat(claims.get(JwtService.ROLE_CLAIM, String.class)).isEqualTo("ADVERTISER");
        assertThat(response.refreshToken()).isEqualTo("refresh-raw");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(900);
    }

    @Test
    void aWrongPasswordIsRefusedAndNoRefreshTokenIsCreated() {
        when(profileRepository.findByEmail(EMAIL)).thenReturn(Optional.of(activeAdvertiser()));

        assertThatThrownBy(() -> authService.login(new LoginRequest(EMAIL, "WrongPassword1")))
                .isInstanceOf(BadCredentialsException.class);// كيقبل حتى الـ sous-classes.

        verifyNoInteractions(refreshTokenService);
    }

    @Test
    void anUnknownEmailGivesTheSameErrorAsAWrongPassword() {
        when(profileRepository.findByEmail("x@mail.com")).thenReturn(Optional.empty());

        // UsernameNotFoundException est masquée par Spring : le client ne sait pas si l'email existe
        assertThatThrownBy(() -> authService.login(new LoginRequest("x@mail.com", RAW_PASSWORD)))
                .isExactlyInstanceOf(BadCredentialsException.class);

        verifyNoInteractions(refreshTokenService);
    }

    @Test
    void aPendingProfileGetsNoToken() {
        when(profileRepository.findByEmail(EMAIL)).thenReturn(Optional.of(advertiser()));   // PENDING par défaut

        assertThatThrownBy(() -> authService.login(new LoginRequest(EMAIL, RAW_PASSWORD)))
                .isInstanceOf(DisabledException.class);

        verifyNoInteractions(refreshTokenService);
    }

    @Test
    void aSuspendedProfileGetsNoToken() {
        Advertiser suspended = activeAdvertiser();
        suspended.suspend();
        when(profileRepository.findByEmail(EMAIL)).thenReturn(Optional.of(suspended));

        assertThatThrownBy(() -> authService.login(new LoginRequest(EMAIL, RAW_PASSWORD)))
                .isInstanceOf(LockedException.class);

        verifyNoInteractions(refreshTokenService);
    }

        @Test
    void aValidRefreshTokenGivesANewAccessTokenAndTheRotatedRefreshToken() {
        ProfilePrincipal principal = ProfilePrincipal.from(activeAdvertiser());
        when(refreshTokenService.rotate("refresh-1"))
                .thenReturn(new RefreshTokenService.Rotation(principal, "refresh-2"));

        AuthResponse response = authService.refresh(new RefreshRequest("refresh-1"));

        Claims claims = Jwts.parser().verifyWith(KEY).build()
                .parseSignedClaims(response.accessToken()).getPayload();
        assertThat(claims.getSubject()).isEqualTo("7");
        assertThat(response.refreshToken()).isEqualTo("refresh-2");
    }

    @Test
    void aRefusedRefreshTokenGivesNoNewToken() {
        when(refreshTokenService.rotate("bad"))
                .thenThrow(new InvalidRefreshTokenException("Refresh token inconnu"));

        assertThatThrownBy(() -> authService.refresh(new RefreshRequest("bad")))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }
}