package com.affiliateLink.affiliate.internal.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import com.affiliateLink.affiliate.internal.entity.Conversion;
import com.affiliateLink.affiliate.internal.entity.ConversionType;

/** Conversion renvoyée à la marque : la même à la création (201) et pour une déclaration renvoyée (200). */
public record ConversionResponse(
        Long id,
        UUID clickId,
        String orderId,
        ConversionType type,
        LocalDateTime createdAt) {

    public static ConversionResponse from(Conversion conversion) {
        return new ConversionResponse(conversion.getId(), conversion.getClickId(), conversion.getOrderId(),
                conversion.getType(), conversion.getCreatedAt());
    }
}