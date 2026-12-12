package com.affiliateLink.affiliate.internal.dto;

import java.math.BigDecimal;

/**
 * Montants des commissions par statut. Un SUM SQL sans ligne renvoie NULL : ramené à 0 ici.
 */
public record CommissionTotals(
        BigDecimal pending,      // EN_ATTENTE
        BigDecimal validated,    // VALIDEE
        BigDecimal refused) {    // REFUSEE

    public static final CommissionTotals NONE = new CommissionTotals(null, null, null);

    public CommissionTotals {
        pending = orZero(pending);
        validated = orZero(validated);
        refused = orZero(refused);
    }

    /** Gains du publisher, ou montant engagé côté advertiser : une commission refusée n'en fait pas partie. */
    public BigDecimal gains() {// why not validated becouse f pending = 0، يعني gains() == validated == 50
        return pending.add(validated);
    }

    private static BigDecimal orZero(BigDecimal amount) {
        return amount == null ? BigDecimal.ZERO : amount;
    }
}