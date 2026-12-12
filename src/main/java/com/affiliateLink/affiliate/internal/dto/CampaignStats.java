package com.affiliateLink.affiliate.internal.dto;

import java.math.BigDecimal;

/**
 * Performances d'une campagne, vues par son advertiser (scénario 6.1.2) : mêmes indicateurs que
 * ParticipationStats, toutes participations confondues, plus le budget.
 */
public record CampaignStats(
        Long campaignId,
        long clicks,
        long nonBillableClicks,
        long conversions,
        CommissionTotals commissions,
        BigDecimal budgetEngaged,    // EN_ATTENTE + VALIDEE (affiliate_campaign_budgets.engaged)
        BigDecimal budgetTotal) {

    public CampaignStats {
        ParticipationStats.requireCounts(clicks, nonBillableClicks, conversions);
        commissions = (commissions == null) ? CommissionTotals.NONE : commissions;
        budgetEngaged = (budgetEngaged == null) ? BigDecimal.ZERO : budgetEngaged;
        if (budgetTotal == null) {
            throw new IllegalArgumentException("Le budget total d'une campagne est obligatoire");
        }
    }

    public long billableClicks() {
        return clicks - nonBillableClicks;
    }

    public BigDecimal budgetRemaining() {
        return budgetTotal.subtract(budgetEngaged);
    }
}