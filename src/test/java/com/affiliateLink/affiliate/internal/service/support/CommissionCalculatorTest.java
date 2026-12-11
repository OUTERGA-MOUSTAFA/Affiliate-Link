package com.affiliateLink.affiliate.internal.service.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.affiliateLink.affiliate.internal.service.support.CommissionCalculator;
import com.affiliateLink.common.ConflictException;
import com.affiliateLink.offer.CampaignInfo;

class CommissionCalculatorTest {

    private final CommissionCalculator calculator = new CommissionCalculator();

    @ParameterizedTest(name = "{0} : {1} MAD")
    @CsvSource({
            "CPC,       400.00",   // « Sérum éclat », scénario 4.2
            "CPL,        12.50",
            "CPA_FIXED,  50.00",   // « Crème solaire », scénario 4.1
    })
    void aFixedModelPaysThePayoutValueOfTheCampaign(String model, String payoutValue) {
        assertThat(calculator.amountFor(campaign(model, payoutValue))).isEqualByComparingTo(payoutValue);
    }

    @Test
    void aPercentageIsRefusedUntilTheOrderAmountIsKnown() {
        assertThatThrownBy(() -> calculator.amountFor(campaign("CPA_PERCENT", "10.00")))
                .isInstanceOf(ConflictException.class)
                .hasMessage(CommissionCalculator.CPA_PERCENT_NOT_SUPPORTED);
    }

    @Test
    void anUnknownModelIsAProgrammingErrorNotABusinessRefusal() {
        assertThatThrownBy(() -> calculator.amountFor(campaign("CPM", "2.00")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CPM");
    }

    @Test
    void aMissingModelIsAProgrammingError() {
        assertThatThrownBy(() -> calculator.amountFor(campaign(null, "2.00")))
                .isInstanceOf(IllegalStateException.class);
    }

    private static CampaignInfo campaign(String payoutModel, String payoutValue) {
        return new CampaignInfo(7L, 3L, 1L, "Crème solaire", LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1),
                new BigDecimal("1000.00"), payoutModel, new BigDecimal(payoutValue), "ACTIVE",
                "https://shop.ma/creme");
    }
}