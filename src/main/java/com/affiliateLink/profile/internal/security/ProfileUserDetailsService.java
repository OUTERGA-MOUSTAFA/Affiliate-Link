package com.affiliateLink.profile.internal.security;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.affiliateLink.profile.internal.repository.ProfileRepository;

@Service
public class ProfileUserDetailsService implements UserDetailsService {

    private final ProfileRepository profileRepository;

    public ProfileUserDetailsService(ProfileRepository profileRepository) {
        this.profileRepository = profileRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {

        return profileRepository.findByEmail(email).map(ProfilePrincipal::from)
                .orElseThrow(() -> new UsernameNotFoundException("Profil introuvable"));
    }
}
