package com.affiliateLink.affiliate.internal.dto;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Montants des commissions par statut. Un SUM SQL sans ligne renvoie NULL :
 * ramené à 0 ici.
 */
public record CommissionTotals(
        BigDecimal pending, // EN_ATTENTE
        BigDecimal validated, // VALIDEE
        BigDecimal refused) { // REFUSEE

    public static final CommissionTotals NONE = new CommissionTotals(null, null, null);

    public CommissionTotals {
        pending = orZero(pending);
        validated = orZero(validated);
        refused = orZero(refused);
    }

    /**
     * Gains du publisher, ou montant engagé côté advertiser : EN_ATTENTE + VALIDEE.
     * Une commission refusée n'en fait pas partie (son montant a été rendu au
     * budget).
     */
    @JsonProperty("gains")
    public BigDecimal gains() {
        return pending.add(validated);
    }

    private static BigDecimal orZero(BigDecimal amount) {
        return amount == null ? BigDecimal.ZERO : amount;
    }
}