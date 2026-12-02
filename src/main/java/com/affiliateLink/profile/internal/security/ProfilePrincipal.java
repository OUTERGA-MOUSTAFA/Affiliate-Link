package com.affiliateLink.profile.internal.security;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.affiliateLink.profile.Role;
import com.affiliateLink.profile.internal.entity.Profile;
import com.affiliateLink.profile.internal.entity.ProfileStatus;

/**
 * Adapte un Profile au contrat UserDetails de Spring Security.
 * Garde l'id du profil : il servira de "sub" dans le JWT.
 */
final class ProfilePrincipal implements UserDetails, CredentialsContainer {
    
     private final Long id;
    private final String email;
    private String password;            // pas final : effacé après l'authentification
    private final Role role;
    private final ProfileStatus status;

    private ProfilePrincipal(Long id, String email, String password, Role role, ProfileStatus status) {
        this.id = id;
        this.email = email;
        this.password = password;
        this.role = role;
        this.status = status;
    }

    static ProfilePrincipal from(Profile profile) {
        return new ProfilePrincipal(
                profile.getId(),
                profile.getEmail(),
                profile.getPassword(),
                profile.getRole(),
                profile.getStatus());
    }

    Long getId() {
        return id;
    }

    Role getRole() {
        return role;
    }

    @Override
    public String getUsername() {
        return email;                   // l'identifiant de connexion est l'email
    }

    @Override
    public String getPassword() {
        return password;                // le hash BCrypt, comparé par Spring
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        // hasRole("ADMIN") cherche "ROLE_ADMIN" : le préfixe est obligatoire
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public boolean isEnabled() {
        return status != ProfileStatus.PENDING;      // non activé -> DisabledException
    }

    @Override
    public boolean isAccountNonLocked() {
        return status != ProfileStatus.SUSPENDED;    // suspendu -> LockedException
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public void eraseCredentials() {// مسح الباسوورد من الرام من بعد ما تدخل بنجاح
        this.password = null;           // Spring l'appelle après une connexion réussie pour libirie passord
    }

    @Override
    public String toString() {
        return "ProfilePrincipal[id=" + id + ", role=" + role + "]";   // jamais d'email ni de hash (loi 09-08)
    }
}
