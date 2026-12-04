package com.affiliateLink.profile.internal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.affiliateLink.profile.internal.repository.RefreshTokenRepository;

@ExtendWith(MockitoExtension.class)
class RefreshTokenPurgeTest {

    @Mock RefreshTokenRepository refreshTokenRepository;
    @InjectMocks RefreshTokenPurge purge;

    @Test
    void thePurgeDeletesTokensExpiredBeforeNow() {
        Instant before = Instant.now();

        purge.purgeExpired();

        ArgumentCaptor<Instant> limit = ArgumentCaptor.forClass(Instant.class);
        verify(refreshTokenRepository).deleteExpiredBefore(limit.capture());
        assertThat(limit.getValue()).isBetween(before, Instant.now());
    }
}