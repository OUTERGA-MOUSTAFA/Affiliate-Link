package com.affiliateLink.affiliate.internal.entity;

import java.time.LocalDateTime;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Participation d'un publisher à une campagne, avec son code d'affiliation (/r/{code}).
 * campaignId et publisherId sont des identifiants des modules offer et profile :
 * aucune relation JPA vers leurs entités.
 */
@Entity
@Table(name = "affiliate_participations")
public class Participation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "campaign_id", nullable = false, updatable = false)
    private Long campaignId;

    @Column(name = "publisher_id", nullable = false, updatable = false)
    private Long publisherId;

    @Column(nullable = false, updatable = false, length = 16)
    private String code;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Participation() {
        // pour JPA
    }

    public Participation(Long campaignId, Long publisherId, String code) {
        this.campaignId = Objects.requireNonNull(campaignId, "campaignId");
        this.publisherId = Objects.requireNonNull(publisherId, "publisherId");
        this.code = Objects.requireNonNull(code, "code");
        this.active = true;
        this.createdAt = LocalDateTime.now();
    }

    /** Appelé quand la campagne est mise en pause ou archivée (US8). Sans effet si déjà inactive. */
    public void deactivate() {
        this.active = false;
    }

    public Long getId() { return id; }

    public Long getCampaignId() { return campaignId; }

    public Long getPublisherId() { return publisherId; }

    public String getCode() { return code; }

    public boolean isActive() { return active; }

    public LocalDateTime getCreatedAt() { return createdAt; }

    @Override
    public String toString() {
        return "Participation[id=" + id + ", campaignId=" + campaignId + ", publisherId=" + publisherId
                + ", active=" + active + "]";
    }
}