package com.affiliateLink.affiliate.internal.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class StatsTest {

    // ---------- Scénario 6.1 : les chiffres attendus ----------

    @Test
    void aminesParticipationAfterScenarios21To52() {
        ParticipationStats amine = new ParticipationStats(1L, 7L, "aB3dE5gH7j", 3, 1, 2,
                new CommissionTotals(BigDecimal.ZERO, new BigDecimal("50.00"), new BigDecimal("50.00")));

        assertThat(amine.clicks()).isEqualTo(3);
        assertThat(amine.nonBillableClicks()).isEqualTo(1);
        assertThat(amine.billableClicks()).isEqualTo(2);
        assertThat(amine.conversions()).isEqualTo(2);
        assertThat(amine.commissions().validated()).isEqualByComparingTo("50.00");
        assertThat(amine.commissions().gains()).isEqualByComparingTo("50.00");   // le refus n'est pas compté
    }

    @Test
    void salmasCampaignAfterScenarios21To52() {
        CampaignStats salma = new CampaignStats(7L, 3, 1, 2,
                new CommissionTotals(BigDecimal.ZERO, new BigDecimal("50.00"), new BigDecimal("50.00")),
                new BigDecimal("50.00"), new BigDecimal("1000.00"));

        assertThat(salma.budgetEngaged()).isEqualByComparingTo("50.00");
        assertThat(salma.budgetTotal()).isEqualByComparingTo("1000.00");
        assertThat(salma.budgetRemaining()).isEqualByComparingTo("950.00");
    }

    // ---------- SUM sans ligne : NULL ramené à 0 ----------

    @Test
    void missingAmountsAreZero() {
        CommissionTotals none = new CommissionTotals(null, null, null);

        assertThat(none.pending()).isEqualByComparingTo("0");
        assertThat(none.validated()).isEqualByComparingTo("0");
        assertThat(none.refused()).isEqualByComparingTo("0");
        assertThat(none.gains()).isEqualByComparingTo("0");
    }

    @Test
    void aParticipationWithoutCommissionHasZeroTotals() {
        ParticipationStats fresh = new ParticipationStats(1L, 7L, "aB3dE5gH7j", 0, 0, 0, null);

        assertThat(fresh.commissions()).isEqualTo(CommissionTotals.NONE);
        assertThat(fresh.commissions().gains()).isEqualByComparingTo("0");
    }

    @Test
    void aCampaignWithoutBudgetLineHasNothingEngaged() {
        CampaignStats fresh = new CampaignStats(7L, 0, 0, 0, null, null, new BigDecimal("1000.00"));

        assertThat(fresh.budgetEngaged()).isEqualByComparingTo("0");
        assertThat(fresh.budgetRemaining()).isEqualByComparingTo("1000.00");
    }

    // ---------- gains : pending + validated, jamais refused ----------

    @Test
    void pendingCommissionsAreCountedInTheGainsButNotRefusedOnes() {
        CommissionTotals totals = new CommissionTotals(
                new BigDecimal("400.00"), new BigDecimal("50.00"), new BigDecimal("50.00"));

        assertThat(totals.gains()).isEqualByComparingTo("450.00");
    }

    // ---------- compteurs incohérents ----------

    @Test
    void moreNonBillableClicksThanClicksIsRefused() {
        assertThatThrownBy(() -> new ParticipationStats(1L, 7L, "aB3dE5gH7j", 1, 2, 0, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aNegativeCounterIsRefused() {
        assertThatThrownBy(() -> new CampaignStats(7L, -1, 0, 0, null, null, new BigDecimal("1000.00")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aCampaignNeedsItsTotalBudget() {
        assertThatThrownBy(() -> new CampaignStats(7L, 0, 0, 0, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}