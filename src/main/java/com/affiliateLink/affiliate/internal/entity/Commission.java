package com.affiliateLink.affiliate.internal.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

import com.affiliateLink.common.InvalidStatusTransitionException;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Rémunération d'un publisher : un clic facturable (CPC, conversionId null) ou
 * une conversion (CPL, CPA).
 * Naît EN_ATTENTE ; son montant a été réservé dans le budget de la campagne.
 */
@Entity
@Table(name = "affiliate_commissions")
public class Commission {

    static final int MAX_REASON_LENGTH = 255; // reason VARCHAR(255) dans V16

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "participation_id", nullable = false, updatable = false)
    private Long participationId;

    @Column(name = "click_id", nullable = false, updatable = false)
    private UUID clickId;

    @Column(name = "conversion_id", updatable = false)
    private Long conversionId;

    @Column(nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CommissionStatus status;

    @Column(length = 255)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Commission() {
        // pour JPA
    }

    public Commission(Long participationId, UUID clickId, Long conversionId, BigDecimal amount,
            LocalDateTime createdAt) {
        this.participationId = Objects.requireNonNull(participationId, "participationId");
        this.clickId = Objects.requireNonNull(clickId, "clickId");
        this.conversionId = conversionId; // null en CPC
        this.amount = Objects.requireNonNull(amount, "amount");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.status = CommissionStatus.EN_ATTENTE; // « une commission naît au statut EN_ATTENTE »
    }

    public void validate() {
        requirePending(CommissionStatus.VALIDEE);
        status = CommissionStatus.VALIDEE;
    }

    /**
     * EN_ATTENTE → REFUSEE, avec un motif obligatoire (scénario 5.2).
     * Le montant doit ensuite être rendu au budget de la campagne (service).
     *
     * @throws IllegalArgumentException motif absent, vide ou trop long
     */
    public void refuse(String reason) {
        requirePending(CommissionStatus.REFUSEE);
        String cleaned = (reason == null) ? "" : reason.strip();
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("Un motif est obligatoire pour refuser une commission");
        }
        if (cleaned.length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException("Le motif dépasse " + MAX_REASON_LENGTH + " caractères");
        }
        this.reason = cleaned;
        this.status = CommissionStatus.REFUSEE;
    }

    public boolean isPending() {
        return status == CommissionStatus.EN_ATTENTE;
    }

    /**
     * Une commission validée ou refusée ne change plus de statut (scénario 5.2.5).
     */
    private void requirePending(CommissionStatus target) {
        if (!isPending()) {
            throw new InvalidStatusTransitionException(
                    "Une commission " + status + " ne peut plus passer à " + target);
        }
    }

    public Long getId() {
        return id;
    }

    public Long getParticipationId() {
        return participationId;
    }

    public UUID getClickId() {
        return clickId;
    }

    public Long getConversionId() {
        return conversionId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public CommissionStatus getStatus() {
        return status;
    }

    public String getReason() {
        return reason;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public String toString() {
        return "Commission[id=" + id + ", participationId=" + participationId + ", amount=" + amount
                + ", status=" + status + "]";
    }
}