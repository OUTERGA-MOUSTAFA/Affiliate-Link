package com.affiliateLink.affiliate.internal.entity;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Budget d'une campagne vu par affiliate : total copié depuis OfferApi, engaged
 * géré ici.
 * Créé à la première commission (CampaignBudgetInitializer), jamais par JPA
 * directement.
 */
@Entity
@Table(name = "affiliate_campaign_budgets")
public class CampaignBudget {

    @Id
    @Column(name = "campaign_id")
    private Long campaignId; // identifiant du module offer : jamais généré ici

    @Column(nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal total;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal engaged;

    protected CampaignBudget() {
        // pour JPA
    }

    public Long getCampaignId() {
        return campaignId;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public BigDecimal getEngaged() {
        return engaged;
    }

    /** Calculé, jamais stocké : total - engaged. */
    public BigDecimal remaining() {
        return total.subtract(engaged);
    }

    /** Le budget peut-il encore réserver ce montant ? engaged + amount <= total. */
    public boolean canEngage(BigDecimal amount) {
        return engaged.add(amount).compareTo(total) <= 0;
    }

    /**
     * Réserve le montant. À appeler sur une ligne verrouillée (findByIdForUpdate),
     * après canEngage.
     */
    public void engage(BigDecimal amount) {
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("Le montant réservé doit être positif");
        }
        if (!canEngage(amount)) {
            throw new IllegalStateException("Réservation au-delà du budget de la campagne " + campaignId);
        }
        engaged = engaged.add(amount);
    }

    /**
     * Rend un montant au budget (commission refusée). À appeler sur une ligne
     * verrouillée (findByIdForUpdate).
     */
    public void release(BigDecimal amount) {
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("Le montant libéré doit être positif");
        }
        if (amount.compareTo(engaged) > 0) {
            throw new IllegalStateException("Libération supérieure au montant engagé sur la campagne " + campaignId);
        }
        engaged = engaged.subtract(amount);
    }

    @Override
    public String toString() {
        return "CampaignBudget[campaignId=" + campaignId + ", total=" + total + ", engaged=" + engaged + "]";
    }
}