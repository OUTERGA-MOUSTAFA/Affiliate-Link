package com.affiliateLink.profile.internal.entity;

import com.affiliateLink.profile.Role;

import jakarta.persistence.Entity;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;

/** Administrateur de la plateforme : gère les profils (activation, suspension). */
@Entity
@Table(name = "profile_admins")
@PrimaryKeyJoinColumn(name = "id")
public class Admin extends Profile {

    protected Admin() { // JPA
    }

    public Admin(String email, String encodedPassword) {
        super(email, encodedPassword);
    }

    @Override
    public Role getRole() {
        return Role.ADMIN;
    }
}