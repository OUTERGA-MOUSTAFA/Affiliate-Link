package com.affiliateLink.affiliate.internal.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import com.affiliateLink.affiliate.internal.entity.CommissionStatus;

class PublisherCommissionTest {

    @ParameterizedTest(name = "{0} : comptée = {1}")
    @CsvSource({ "EN_ATTENTE, true", "VALIDEE, true", "REFUSEE, false" })
    void onlyARefusedCommissionIsLeftOutOfTheGains(CommissionStatus status, boolean counted) {
        PublisherCommission commission = new PublisherCommission(1L, 7L, new BigDecimal("50.00"), status,
                status == CommissionStatus.REFUSEE ? "commande annulée" : null, LocalDateTime.of(2026, 12, 13, 12, 0));

        assertThat(commission.countedInGains()).isEqualTo(counted);
    }
}