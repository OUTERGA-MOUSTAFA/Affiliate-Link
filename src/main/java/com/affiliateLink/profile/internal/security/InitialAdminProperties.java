package com.affiliateLink.profile.internal.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Admin initial lu depuis ADMIN_EMAIL / ADMIN_PASSWORD. */
@ConfigurationProperties(prefix = "admin")
public record InitialAdminProperties(String email, String password) {

    public boolean isConfigured() {
        return email != null && !email.isBlank() && password != null && !password.isBlank();
    }

    @Override
    public String toString() {           // ne jamais afficher le mot de passe ni l'email (loi 09-08)
        return "InitialAdminProperties[configured=" + isConfigured() + "]";
    }
}