package com.affiliateLink.affiliate.internal.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.affiliateLink.affiliate.internal.entity.Participation;

public interface ParticipationRepository extends JpaRepository<Participation, Long> {

    boolean existsByCampaignIdAndPublisherId(Long campaignId, Long publisherId);
}