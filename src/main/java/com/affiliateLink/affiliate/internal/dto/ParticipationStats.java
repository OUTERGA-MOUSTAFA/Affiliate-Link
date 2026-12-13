package com.affiliateLink.affiliate.internal.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 
 * /**
 * Performances d'une participation, vues par son publisher (scénario 6.1.1).
 */
public record ParticipationStats(
        Long participationId,
        Long campaignId,
        String code, // le lien d'affiliation /r/{code}
        long clicks, // tous les clics, facturables ou non
        long nonBillableClicks, // clics répétés dans les 10 minutes
        long conversions,
        CommissionTotals commissions) {

    public ParticipationStats {
        requireCounts(clicks, nonBillableClicks, conversions);
        commissions = (commissions == null) ? CommissionTotals.NONE : commissions;
    }

    /** Clics payés (premier clic d'un visiteur dans la fenêtre de 10 minutes). */
    @JsonProperty("billableClicks")
    public long billableClicks() {
        return clicks - nonBillableClicks;
    }

    static void requireCounts(long clicks, long nonBillableClicks, long conversions) {
        if (clicks < 0 || nonBillableClicks < 0 || conversions < 0) {
            throw new IllegalArgumentException("Un compteur ne peut pas être négatif");
        }
        if (nonBillableClicks > clicks) {
            throw new IllegalArgumentException("Plus de clics non facturables que de clics");
        }
    }
}