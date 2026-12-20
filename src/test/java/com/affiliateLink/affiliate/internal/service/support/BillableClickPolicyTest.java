package com.affiliateLink.affiliate.internal.service.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.affiliateLink.affiliate.internal.config.AffiliateProperties;
import com.affiliateLink.affiliate.internal.repository.ClickRepository;

@ExtendWith(MockitoExtension.class)
class BillableClickPolicyTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 12, 0);
    private static final String HASH = "a".repeat(64);

    @Mock
    ClickRepository clickRepository;

    /** Seule la fenêtre de facturation compte ici ; les autres valeurs sont valides mais neutres. */
    private static AffiliateProperties window(Duration billableClickWindow) {
        return new AffiliateProperties("non-utilisé-ici", billableClickWindow, Duration.ofDays(30));
    }

    @Test
    void aFirstClickIsBillable() {
        BillableClickPolicy policy = new BillableClickPolicy(clickRepository, window(Duration.ofMinutes(10)));
        when(clickRepository.existsByParticipationIdAndIpHashAndBillableTrueAndCreatedAtAfter(
                1L, HASH, NOW.minusMinutes(10))).thenReturn(false);

        assertThat(policy.isBillable(1L, HASH, NOW)).isTrue();
    }

    @Test
    void aRepeatedClickInsideTheWindowIsNotBillable() {
        BillableClickPolicy policy = new BillableClickPolicy(clickRepository, window(Duration.ofMinutes(10)));
        when(clickRepository.existsByParticipationIdAndIpHashAndBillableTrueAndCreatedAtAfter(
                1L, HASH, NOW.minusMinutes(10))).thenReturn(true);

        assertThat(policy.isBillable(1L, HASH, NOW)).isFalse();
    }

    @Test
    void theConfiguredWindowIsUsed() {
        BillableClickPolicy policy = new BillableClickPolicy(clickRepository, window(Duration.ofMinutes(30)));

        policy.isBillable(1L, HASH, NOW);

        verify(clickRepository).existsByParticipationIdAndIpHashAndBillableTrueAndCreatedAtAfter(
                1L, HASH, NOW.minusMinutes(30));
    }

    @Test
    void aZeroOrNegativeWindowIsRefused() {
        assertThatThrownBy(() -> new BillableClickPolicy(clickRepository, window(Duration.ZERO)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new BillableClickPolicy(clickRepository, window(Duration.ofMinutes(-1))))
                .isInstanceOf(IllegalStateException.class);
    }
}