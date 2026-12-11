package com.affiliateLink.affiliate.internal.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import com.affiliateLink.affiliate.internal.entity.Commission;
import com.affiliateLink.affiliate.internal.entity.CommissionStatus;

/** Commission renvoyée à l'advertiser après sa décision. */
public record CommissionResponse(
        Long id,
        UUID clickId,
        Long conversionId,
        BigDecimal amount,
        CommissionStatus status,
        String reason,
        LocalDateTime createdAt) {

    public static CommissionResponse from(Commission commission) {
        return new CommissionResponse(commission.getId(), commission.getClickId(), commission.getConversionId(),
                commission.getAmount(), commission.getStatus(), commission.getReason(), commission.getCreatedAt());
    }
}