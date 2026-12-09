package com.affiliateLink.affiliate.internal.entity;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Inscription (LEAD) ou vente (SALE) déclarée par la marque sur un clic.
 * advertiserId vient du token ; (advertiserId, orderId) est unique : idempotence du postback.
 */
@Entity
@Table(name = "affiliate_conversions")
public class Conversion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "click_id", nullable = false, updatable = false)
    private UUID clickId;

    @Column(name = "advertiser_id", nullable = false, updatable = false)
    private Long advertiserId;

    @Column(name = "order_id", nullable = false, updatable = false, length = 100)
    private String orderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 10)
    private ConversionType type;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Conversion() {
        // pour JPA
    }

    public Conversion(UUID clickId, Long advertiserId, String orderId, ConversionType type, LocalDateTime createdAt) {
        this.clickId = Objects.requireNonNull(clickId, "clickId");
        this.advertiserId = Objects.requireNonNull(advertiserId, "advertiserId");
        this.orderId = Objects.requireNonNull(orderId, "orderId");
        this.type = Objects.requireNonNull(type, "type");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public Long getId() { return id; }

    public UUID getClickId() { return clickId; }

    public Long getAdvertiserId() { return advertiserId; }

    public String getOrderId() { return orderId; }

    public ConversionType getType() { return type; }

    public LocalDateTime getCreatedAt() { return createdAt; }

    @Override
    public String toString() {
        return "Conversion[id=" + id + ", clickId=" + clickId + ", advertiserId=" + advertiserId
                + ", type=" + type + "]";
    }
}