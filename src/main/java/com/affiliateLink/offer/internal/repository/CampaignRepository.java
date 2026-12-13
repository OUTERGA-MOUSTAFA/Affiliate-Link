package com.affiliateLink.offer.internal.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import  org.springframework.data.domain.Pageable;
import com.affiliateLink.offer.internal.entity.Campaign;
import com.affiliateLink.offer.internal.entity.CampaignStatus;

public interface CampaignRepository extends JpaRepository<Campaign, Long> {
    Optional<Campaign> findByOfferIdAndStatus(Long offerId, CampaignStatus status);

    List<Campaign> findByStatus(CampaignStatus status);

    // listener (offer.advertiserId)
    List<Campaign> findByOfferAdvertiserIdAndStatus(Long advertiserId, CampaignStatus status);

    /**
     * Propriété : la campagne existe ET son offre appartient à cet advertiser
     * (c.offer.advertiserId).
     */
    boolean existsByIdAndOfferAdvertiserId(Long id, Long advertiserId);

    /**
     * Campagnes des offres d'un advertiser (filtrage en SQL :
     * c.offer.advertiserId).
     */
    List<Campaign> findByOfferAdvertiserId(Long advertiserId);
    // Écrire une requête qui renvoie les campagnes d’un advertiser dans un statut
    // donné, triées par date de début.

    // @Query("""
    // SELECT c FROM Campaign c
    // WHERE c.offer.advertiserId = :advertiserId
    // AND c.status = :status
    // ORDER BY c.startDate
    // """)
    // List<Campaign>
    // findByAdvertiserIdAndStatusOrderByStartDate(@Param("advertiserId") Long
    // advertiserId,
    // @Param("status") CampaignStatus status);

    Page<Campaign> findByOfferAdvertiserId(Long advertiserId, Pageable pageable);
}
