package com.affiliateLink.affiliate.internal.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.affiliateLink.affiliate.internal.entity.CommissionStatus;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Une commission vue par son publisher (scénario 6.1.1) : une commission refusée apparaît avec son motif,
 * mais son montant n'est pas compté dans les gains (même règle que CommissionTotals.gains()).
 */
public record PublisherCommission(
        Long id,
        Long campaignId,
        BigDecimal amount,
        CommissionStatus status,
        String reason,              // motif du refus, null sinon et null يلا ماشي REFUSEE V16
        LocalDateTime createdAt) {

    // Faux pour une commission refusée : son montant a été rendu au budget, le publisher ne le touchera pas.
    // hina kaythseb gains depende l status
    /**Jackson*/@JsonProperty("countedInGains")
    public boolean countedInGains() {
        return status != CommissionStatus.REFUSEE;
    }
}