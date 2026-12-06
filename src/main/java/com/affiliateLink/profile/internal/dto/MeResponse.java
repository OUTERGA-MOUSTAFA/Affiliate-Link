package com.affiliateLink.profile.internal.dto;

import java.time.LocalDateTime;

import com.affiliateLink.profile.Role;
import com.affiliateLink.profile.internal.entity.Profile;
import com.affiliateLink.profile.internal.entity.ProfileStatus;

/** Profil de l'utilisateur connecté : champs communs à tous les rôles (jamais le mot de passe). */
public record MeResponse(Long id, String email, Role role, ProfileStatus status, LocalDateTime createdAt) {

    public static MeResponse from(Profile profile) {
        return new MeResponse(profile.getId(), profile.getEmail(), profile.getRole(),
                profile.getStatus(), profile.getCreatedAt());
    }
}