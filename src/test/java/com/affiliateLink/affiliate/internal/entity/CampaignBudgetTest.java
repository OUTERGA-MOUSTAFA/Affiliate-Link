package com.affiliateLink.affiliate.internal.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanUtils;
import org.springframework.test.util.ReflectionTestUtils;
class CampaignBudgetTest {

    @Test
    void theLast50MadCanBeEngagedExactly() {
        CampaignBudget budget = budget("1000.00", "950.00");

        assertThat(budget.canEngage(new BigDecimal("50.00"))).isTrue();
        budget.engage(new BigDecimal("50.00"));

        assertThat(budget.getEngaged()).isEqualByComparingTo("1000.00");
        assertThat(budget.remaining()).isEqualByComparingTo("0");
    }

    @Test
    void oneCentAboveTheBudgetIsRefused() {
        CampaignBudget budget = budget("1000.00", "950.00");

        assertThat(budget.canEngage(new BigDecimal("50.01"))).isFalse();
        assertThatThrownBy(() -> budget.engage(new BigDecimal("50.01"))).isInstanceOf(IllegalStateException.class);
        assertThat(budget.getEngaged()).isEqualByComparingTo("950.00");   // inchangé
    }

    @Test
    void aZeroOrNegativeAmountIsNotAReservation() {
        CampaignBudget budget = budget("1000.00", "0");

        assertThatThrownBy(() -> budget.engage(BigDecimal.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> budget.engage(new BigDecimal("-50.00"))).isInstanceOf(IllegalArgumentException.class);
    }

    private static CampaignBudget budget(String total, String engaged) {
        CampaignBudget budget = BeanUtils.instantiateClass(CampaignBudget.class);   // constructeur protégé
        ReflectionTestUtils.setField(budget, "campaignId", 7L);
        ReflectionTestUtils.setField(budget, "total", new BigDecimal(total));
        ReflectionTestUtils.setField(budget, "engaged", new BigDecimal(engaged));
        return budget;
    }


        // ---------- libération (US5) ----------

    @Test
    void refusingCmd1002GivesThe50MadBack() {
        CampaignBudget budget = budget("1000.00", "100.00");   // CMD-1001 + CMD-1002

        budget.release(new BigDecimal("50.00"));

        assertThat(budget.getEngaged()).isEqualByComparingTo("50.00");
        assertThat(budget.remaining()).isEqualByComparingTo("950.00");   // scénario 5.2.4
    }

    @Test
    void releasingMoreThanWhatIsEngagedIsAProgrammingError() {
        CampaignBudget budget = budget("1000.00", "50.00");

        assertThatThrownBy(() -> budget.release(new BigDecimal("50.01"))).isInstanceOf(IllegalStateException.class);
        assertThat(budget.getEngaged()).isEqualByComparingTo("50.00");
    }

    @Test
    void aZeroOrNegativeReleaseIsInvalid() {
        CampaignBudget budget = budget("1000.00", "50.00");

        assertThatThrownBy(() -> budget.release(BigDecimal.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> budget.release(new BigDecimal("-50.00"))).isInstanceOf(IllegalArgumentException.class);
    }
}