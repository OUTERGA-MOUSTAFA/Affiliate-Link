package com.affiliateLink.affiliate.internal.entity;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Budget d'une campagne vu par affiliate : total copié depuis OfferApi, engaged géré ici.
 * Créé à la première commission (CampaignBudgetInitializer), jamais par JPA directement.
 */
@Entity
@Table(name = "affiliate_campaign_budgets")
public class CampaignBudget {

    @Id
    @Column(name = "campaign_id")
    private Long campaignId;          // identifiant du module offer : jamais généré ici

    @Column(nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal total;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal engaged;

    protected CampaignBudget() {
        // pour JPA
    }

    public Long getCampaignId() { return campaignId; }

    public BigDecimal getTotal() { return total; }

    public BigDecimal getEngaged() { return engaged; }

    /** Calculé, jamais stocké : total - engaged. */
    public BigDecimal remaining() {
        return total.subtract(engaged);
    }

    @Override
    public String toString() {
        return "CampaignBudget[campaignId=" + campaignId + ", total=" + total + ", engaged=" + engaged + "]";
    }
}