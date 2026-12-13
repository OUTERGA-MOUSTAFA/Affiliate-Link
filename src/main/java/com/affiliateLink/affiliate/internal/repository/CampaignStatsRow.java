package com.affiliateLink.affiliate.internal.repository;

import java.math.BigDecimal;

import com.affiliateLink.affiliate.internal.dto.CampaignStats;
import com.affiliateLink.affiliate.internal.dto.CommissionTotals;

/** Une ligne de StatsRepository.campaignStats. */
public interface CampaignStatsRow {

    Long getCampaignId();
    Long getClicks();
    Long getNonBillableClicks();
    Long getConversions();
    BigDecimal getPending();
    BigDecimal getValidated();
    BigDecimal getRefused();
    BigDecimal getBudgetEngaged();   // NULL tant qu'aucune commission n'a créé la ligne de budget
    BigDecimal getBudgetTotal();

    /** budgetTotal de la ligne de budget, sinon celui de la campagne (OfferApi). */
    default CampaignStats toStats(BigDecimal campaignBudget) {
        BigDecimal total = (getBudgetTotal() != null) ? getBudgetTotal() : campaignBudget;
        return new CampaignStats(getCampaignId(), getClicks(), getNonBillableClicks(), getConversions(),
                new CommissionTotals(getPending(), getValidated(), getRefused()), getBudgetEngaged(), total);
    }
}