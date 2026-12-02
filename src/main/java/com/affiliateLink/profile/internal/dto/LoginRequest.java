package com.affiliateLink.profile.internal.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank @Email String email,
        @NotBlank String password) {

    // Le toString() automatique d'un record afficherait l'email et le mot de passe (loi 09-08)
    @Override
    public String toString() {
        return "LoginRequest[email=***, password=***]";
    }
}