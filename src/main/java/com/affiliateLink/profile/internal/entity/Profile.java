package com.affiliateLink.profile.internal.entity;

import java.time.LocalDateTime;

import com.affiliateLink.common.InvalidStatusTransitionException;
import com.affiliateLink.profile.Role;
import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.Table;

@Entity
@Table(name = "profile_profiles")
@Inheritance(strategy = InheritanceType.JOINED)
public abstract class Profile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @JsonIgnore
    @Column(nullable = false, unique = true)
    private String email;

    @JsonIgnore// jamais sérialisé, même si l'entité est renvoyée par erreur
    @Column(nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProfileStatus status;

    public abstract Role getRole();

    public Profile() {// hada dyal jpa
    }

    @Column(name = "created_at", updatable = false, nullable = false)
    private LocalDateTime createdAt;

    protected Profile(String email, String encodedPassword) {
        this.email = email;
        this.password = encodedPassword;
        this.status = ProfileStatus.PENDING;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public ProfileStatus getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public String getPassword() { // utilisé seulement par le UserDetailsService
        return password;
    }

    private void transitionTo(ProfileStatus target, ProfileStatus requiredCurrent) {
        if (this.status != requiredCurrent) {
            throw new InvalidStatusTransitionException(
                    "Impossible de passer de " + this.status + " à " + target +
                            " (statut requis : " + requiredCurrent + ")");
        }
        this.status = target;
    }

    public void activate() {

        transitionTo(ProfileStatus.ACTIVE, ProfileStatus.PENDING);
    }

    public void suspend() {
        transitionTo(ProfileStatus.SUSPENDED, ProfileStatus.ACTIVE);
    }

    public void reactivate() {
        transitionTo(ProfileStatus.ACTIVE, ProfileStatus.SUSPENDED);
    }

    /** Sans email ni mot de passe (loi 09-08) : seuls l'id, le rôle et le statut sont affichés. */
    @Override
    public String toString() {
        return getClass().getSimpleName() + "[id=" + id + ", role=" + getRole() + ", status=" + status + "]";
    }
}
