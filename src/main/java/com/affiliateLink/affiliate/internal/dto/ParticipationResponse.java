package com.affiliateLink.affiliate.internal.dto;

import java.time.LocalDateTime;

import com.affiliateLink.affiliate.internal.entity.Participation;

/**
 * Participation renvoyée au publisher, avec son lien d'affiliation complet.
 */
public record ParticipationResponse(
        Long id,
        Long campaignId,
        String code,
        String link,
        boolean active,
        LocalDateTime createdAt) {

    public static ParticipationResponse from(Participation participation, String link) {
        return new ParticipationResponse(participation.getId(), participation.getCampaignId(),
                participation.getCode(), link, participation.isActive(), participation.getCreatedAt());
    }
}