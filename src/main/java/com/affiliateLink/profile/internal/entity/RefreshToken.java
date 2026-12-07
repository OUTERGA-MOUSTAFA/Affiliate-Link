package com.affiliateLink.profile.internal.entity;

import java.time.*;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity 
@Table (name = "profile_refresh_tokens")
public class RefreshToken {

    @Id 
    @GeneratedValue (strategy = GenerationType.IDENTITY)
    private Long id;

    /** SHA-256 du token : la valeur en clair n'est jamais stockée. */
    @Column (name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @ManyToOne (fetch = FetchType.LAZY, optional = false)
    @JoinColumn (name = "profile_id", nullable = false)
    private Profile profile;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private boolean revoked;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected RefreshToken() {
        // JPA
    }

    public RefreshToken(Profile profile, String tokenHash, Instant expiresAt) {
        this.profile = profile;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.revoked = false;
        this.createdAt = Instant.now();
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    /** Utilisable = ni révoqué ni expiré. */
    public boolean isUsable(Instant now) {
        return !revoked && !isExpired(now);
    }

    public void revoke() {
        this.revoked = true;
    }

    public Long getId() { return id; }
    public String getTokenHash() { return tokenHash; }
    public Profile getProfile() { return profile; }
    public Instant getExpiresAt() { return expiresAt; }
    public boolean isRevoked() { return revoked; }
    public Instant getCreatedAt() { return createdAt; }

    // Sans le hash du token.
    @Override
    public String toString() {
        return "RefreshToken[id=" + id + ", revoked=" + revoked + ", expiresAt=" + expiresAt + "]";
    }
}