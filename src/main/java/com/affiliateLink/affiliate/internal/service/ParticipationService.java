package com.affiliateLink.affiliate.internal.service;

import com.affiliateLink.affiliate.internal.entity.Participation;

public interface ParticipationService {

    /**
     * Inscrit le publisher à la campagne et lui attribue un code d'affiliation unique.
     *
     * throws -> com.affiliateLink.common.ResourceNotFoundException campagne inexistante (404)
     * throws -> com.affiliateLink.common.ConflictException publisher non actif, campagne non active
     *         ou participation déjà existante (409)
     */
    Participation join(Long campaignId, Long publisherId);
}