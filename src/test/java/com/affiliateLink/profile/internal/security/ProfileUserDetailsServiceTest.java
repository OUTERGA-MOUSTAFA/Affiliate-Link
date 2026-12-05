package com.affiliateLink.profile.internal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import com.affiliateLink.offer.internal.entity.Niche;
import com.affiliateLink.profile.internal.entity.Advertiser;
import com.affiliateLink.profile.internal.entity.Publisher;
import com.affiliateLink.profile.internal.repository.ProfileRepository;

@ExtendWith(MockitoExtension.class)
class ProfileUserDetailsServiceTest {

    private static final String HASH = "$2a$10$hashBCryptPourLeTest";

    @Mock ProfileRepository profileRepository;
    @InjectMocks ProfileUserDetailsService service;

    private Advertiser advertiser() {
        return new Advertiser("acme@mail.com", HASH, "Acme", "Tech", "https://acme.com");
    }

    private Publisher publisher() {
        return new Publisher("sara@mail.com", HASH, "Sara", "Alami", Niche.TECH, "bio", "MA");
    }

    @Test
    void anAdvertiserIsLoadedWithItsHashAndRole() {
        when(profileRepository.findByEmail("acme@mail.com")).thenReturn(Optional.of(advertiser()));

        UserDetails user = service.loadUserByUsername("acme@mail.com");

        assertThat(user.getUsername()).isEqualTo("acme@mail.com");
        assertThat(user.getPassword()).isEqualTo(HASH);
        assertThat(user.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_ADVERTISER");
    }

    @Test
    void aPublisherGetsThePublisherRole() {
        when(profileRepository.findByEmail("sara@mail.com")).thenReturn(Optional.of(publisher()));

        assertThat(service.loadUserByUsername("sara@mail.com").getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_PUBLISHER");
    }

    @Test
    void anUnknownEmailThrowsWithoutRevealingIt() {
        when(profileRepository.findByEmail("x@mail.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.loadUserByUsername("x@mail.com"))
                .isInstanceOf(UsernameNotFoundException.class)
                .hasMessageNotContaining("x@mail.com");
    }

    @Test
    void aPendingProfileIsDisabled() {
        when(profileRepository.findByEmail("acme@mail.com")).thenReturn(Optional.of(advertiser()));

        UserDetails user = service.loadUserByUsername("acme@mail.com");

        assertThat(user.isEnabled()).isFalse();// non activé -> DisabledException 
        assertThat(user.isAccountNonLocked()).isTrue(); // suspendu -> LockedException
    }

    @Test
    void anActiveProfileIsEnabledAndUnlocked() {
        Advertiser advertiser = advertiser();
        advertiser.activate();
        when(profileRepository.findByEmail("acme@mail.com")).thenReturn(Optional.of(advertiser));

        UserDetails user = service.loadUserByUsername("acme@mail.com");

        assertThat(user.isEnabled()).isTrue(); 
        assertThat(user.isAccountNonLocked()).isTrue();
    }

    @Test
    void aSuspendedProfileIsLocked() {
        Advertiser advertiser = advertiser(); 
        advertiser.activate();
        advertiser.suspend();
        when(profileRepository.findByEmail("acme@mail.com")).thenReturn(Optional.of(advertiser));

        assertThat(service.loadUserByUsername("acme@mail.com").isAccountNonLocked()).isFalse();
    }

    @Test
    void toStringNeverShowsTheEmailNorTheHash() {
        when(profileRepository.findByEmail("acme@mail.com")).thenReturn(Optional.of(advertiser()));

        assertThat(service.loadUserByUsername("acme@mail.com").toString())
                .doesNotContain("acme@mail.com")
                .doesNotContain(HASH);
    }
}