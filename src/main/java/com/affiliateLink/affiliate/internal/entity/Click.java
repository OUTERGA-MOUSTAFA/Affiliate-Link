package com.affiliateLink.affiliate.internal.entity;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Clic sur un lien d'affiliation (/r/{code}). Toujours enregistré, facturable ou non.
 * ipHash : empreinte HMAC de l'IP (IpHasher), jamais l'IP en clair.
 */
@Entity
@Table(name = "affiliate_clicks")
public class Click {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "participation_id", nullable = false, updatable = false)
    private Long participationId;

    @Column(name = "ip_hash", nullable = false, updatable = false, length = 64)
    private String ipHash;

    @Column(nullable = false, updatable = false)
    private boolean billable;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Click() {
        // pour JPA
    }

    public Click(Long participationId, String ipHash, boolean billable, LocalDateTime createdAt) {
        this.participationId = Objects.requireNonNull(participationId, "participationId");
        this.ipHash = Objects.requireNonNull(ipHash, "ipHash");
        this.billable = billable;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public UUID getId() { return id; }

    public Long getParticipationId() { return participationId; }

    public String getIpHash() { return ipHash; }

    public boolean isBillable() { return billable; }

    public LocalDateTime getCreatedAt() { return createdAt; }

    @Override
    public String toString() {
        // pas d'ipHash : rien qui identifie le visiteur dans un log
        return "Click[id=" + id + ", participationId=" + participationId + ", billable=" + billable + "]";
    }
}