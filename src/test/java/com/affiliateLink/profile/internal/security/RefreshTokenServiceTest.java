package com.affiliateLink.profile.internal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.affiliateLink.profile.internal.entity.Advertiser;
import com.affiliateLink.profile.internal.entity.RefreshToken;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import com.affiliateLink.profile.internal.repository.RefreshTokenRepository;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock RefreshTokenRepository refreshTokenRepository;
    @Mock ProfileRepository profileRepository;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties("unused", Duration.ofMinutes(15), Duration.ofDays(7));
        service = new RefreshTokenService(refreshTokenRepository, profileRepository, properties);
        when(profileRepository.getReferenceById(7L))
                .thenReturn(new Advertiser("acme@mail.com", "$2a$10$hash", "Acme", "Tech", "https://acme.com"));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private RefreshToken savedToken() {
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void onlyTheHashIsStoredNeverTheRawToken() {
        String raw = service.create(7L);
        RefreshToken saved = savedToken();

        assertThat(saved.getTokenHash()).isNotEqualTo(raw).hasSize(64);
        assertThat(saved.getTokenHash()).isEqualTo(RefreshTokenService.hash(raw));
    }

    @Test
    void theTokenExpiresInSevenDays() {
        Instant before = Instant.now();
        service.create(7L);

        assertThat(savedToken().getExpiresAt())
                .isBetween(before.plus(Duration.ofDays(7)), Instant.now().plus(Duration.ofDays(7)));
    }

    @Test
    void twoTokensAreNeverEqual() {
        assertThat(service.create(7L)).isNotEqualTo(service.create(7L));
    }
}