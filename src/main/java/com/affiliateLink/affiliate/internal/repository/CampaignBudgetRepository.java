package com.affiliateLink.affiliate.internal.repository;

import java.math.BigDecimal;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.affiliateLink.affiliate.internal.entity.CampaignBudget;

import jakarta.persistence.LockModeType;

public interface CampaignBudgetRepository extends JpaRepository<CampaignBudget, Long> {

    /**
     * Crée la ligne de budget si elle n'existe pas encore ; ne fait rien sinon, sans erreur,
     * même si une autre transaction la crée au même instant.
     *
     * return 1 si la ligne vient d'être créée, 0 si elle existait déjà
     */
    @Modifying
    @Query(value = """
            INSERT INTO affiliate_campaign_budgets (campaign_id, total)
            VALUES (:campaignId, :total)
            ON CONFLICT (campaign_id) DO NOTHING""", nativeQuery = true)
    int insertIfAbsent(@Param("campaignId") Long campaignId, @Param("total") BigDecimal total);

        /** SELECT ... FOR UPDATE : verrouille la ligne jusqu'à la fin de la transaction. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM CampaignBudget b WHERE b.campaignId = :campaignId")
    Optional<CampaignBudget> findByIdForUpdate(@Param("campaignId") Long campaignId);
}