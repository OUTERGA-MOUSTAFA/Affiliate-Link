package com.affiliateLink.profile.internal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.affiliateLink.profile.internal.entity.Advertiser;
import com.affiliateLink.profile.internal.entity.RefreshToken;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import com.affiliateLink.profile.internal.repository.RefreshTokenRepository;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    private static final String RAW = "raw-refresh-token";

    @Mock
    RefreshTokenRepository refreshTokenRepository;
    @Mock
    ProfileRepository profileRepository;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties("unused", Duration.ofMinutes(15), Duration.ofDays(7));
        service = new RefreshTokenService(refreshTokenRepository, profileRepository, properties);
    }

    // ---------- helpers ----------

    private Advertiser activeAdvertiser() {
        Advertiser advertiser = new Advertiser("acme@mail.com", "$2a$10$hash", "Acme", "Tech", "https://acme.com");
        ReflectionTestUtils.setField(advertiser, "id", 7L);
        advertiser.activate();
        return advertiser;
    }

    /** Un token stocké pour RAW, qui expire dans `expiresIn`. */
    private RefreshToken storedToken(Advertiser owner, Duration expiresIn) {
        RefreshToken token = new RefreshToken(owner, RefreshTokenService.hash(RAW), Instant.now().plus(expiresIn));
        when(refreshTokenRepository.findByTokenHash(RefreshTokenService.hash(RAW))).thenReturn(Optional.of(token));
        return token;
    }

    private RefreshToken lastSaved() {
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        return captor.getValue();
    }

    // ---------- create ----------

    @Test
    void createStoresOnlyTheHashForSevenDays() {
        when(profileRepository.getReferenceById(7L)).thenReturn(activeAdvertiser());
        Instant before = Instant.now();

        String raw = service.create(7L);

        RefreshToken saved = lastSaved();
        assertThat(saved.getTokenHash()).isNotEqualTo(raw).isEqualTo(RefreshTokenService.hash(raw)).hasSize(64);
        assertThat(saved.getExpiresAt()).isBetween(before.plus(Duration.ofDays(7)),
                Instant.now().plus(Duration.ofDays(7)));
    }

    @Test
    void twoCreatedTokensAreNeverEqual() {
        when(profileRepository.getReferenceById(7L)).thenReturn(activeAdvertiser());

        assertThat(service.create(7L)).isNotEqualTo(service.create(7L));
    }

    // ---------- rotate : cas nominal ----------

    @Test
    void rotationRevokesTheOldTokenAndIssuesANewOne() {
        RefreshToken old = storedToken(activeAdvertiser(), Duration.ofDays(7));

        RefreshTokenService.Rotation rotation = service.rotate(RAW);

        assertThat(old.isRevoked()).isTrue(); // usage unique
        assertThat(rotation.principal().getId()).isEqualTo(7L);
        assertThat(rotation.refreshToken()).isNotEqualTo(RAW);
        assertThat(lastSaved().getTokenHash()).isEqualTo(RefreshTokenService.hash(rotation.refreshToken()));
    }

    // ---------- rotate : refus ----------

    @Test
    void anUnknownTokenIsRefused() {
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rotate(RAW)).isInstanceOf(InvalidRefreshTokenException.class);
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void anExpiredTokenIsRefused() {
        storedToken(activeAdvertiser(), Duration.ofSeconds(-1));

        assertThatThrownBy(() -> service.rotate(RAW)).isInstanceOf(InvalidRefreshTokenException.class);
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void aReusedTokenRevokesEveryTokenOfTheProfile() {
        RefreshToken old = storedToken(activeAdvertiser(), Duration.ofDays(7));
        old.revoke(); // déjà utilisé une fois

        assertThatThrownBy(() -> service.rotate(RAW)).isInstanceOf(InvalidRefreshTokenException.class);
        verify(refreshTokenRepository).revokeAllByProfileId(7L);
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void aSuspendedProfileCannotRenewItsSession() {
        Advertiser suspended = activeAdvertiser();
        suspended.suspend();
        storedToken(suspended, Duration.ofDays(7));

        assertThatThrownBy(() -> service.rotate(RAW)).isInstanceOf(InvalidRefreshTokenException.class);
        verify(refreshTokenRepository, never()).save(any());
        verify(refreshTokenRepository, never()).revokeAllByProfileId(anyLong());
    }

    @Test
    void theErrorMessageNeverContainsTheToken() {
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rotate(RAW)).hasMessageNotContaining(RAW);
    }

    // ---------- revoke (logout) ----------

    @Test
    void logoutRevokesTheTokenOfTheConnectedProfile() {
        RefreshToken token = storedToken(activeAdvertiser(), Duration.ofDays(7)); // profil 7

        service.revoke(RAW, 7L);

        assertThat(token.isRevoked()).isTrue();
    }

    @Test
    void logoutCannotRevokeTheTokenOfAnotherProfile() {
        RefreshToken token = storedToken(activeAdvertiser(), Duration.ofDays(7)); // profil 7

        service.revoke(RAW, 8L); // connecté : profil 8

        assertThat(token.isRevoked()).isFalse();
    }

    @Test
    void logoutWithAnUnknownTokenDoesNothing() {
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.empty());

        service.revoke(RAW, 7L); // aucune exception

        verify(refreshTokenRepository, never()).revokeAllByProfileId(anyLong());
    }

    @Test
    void logoutEverywhereRevokesEveryTokenOfTheProfile() {
        when(refreshTokenRepository.revokeAllByProfileId(7L)).thenReturn(3);

        assertThat(service.revokeAll(7L)).isEqualTo(3);
        verify(refreshTokenRepository).revokeAllByProfileId(7L);
    }
}