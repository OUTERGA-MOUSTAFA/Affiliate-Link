package com.affiliateLink.profile.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.affiliateLink.common.DuplicateEmailException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.profile.internal.dto.AdvertiserCreateRequest;
import com.affiliateLink.profile.internal.entity.Advertiser;
import com.affiliateLink.profile.internal.entity.ProfileStatus;
import com.affiliateLink.profile.internal.repository.AdvertiserRepository;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import com.affiliateLink.profile.internal.service.impliments.AdvertiserServiceImpl;

@ExtendWith(MockitoExtension.class)
class AdvertiserServiceImplTest {

    private static final String RAW_PASSWORD = "Password123!";

    @Mock AdvertiserRepository advertiserRepository;
    @Mock ProfileRepository profileRepository;

    // Vrai BCrypt (pas un mock) : on veut vérifier que le hash est réellement valide
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private AdvertiserServiceImpl advertiserService;

    private final AdvertiserCreateRequest request = new AdvertiserCreateRequest(
            "acme@mail.com", RAW_PASSWORD, "Acme", "Tech", "https://acme.com");

    @BeforeEach
    void setUp() {
        advertiserService = new AdvertiserServiceImpl(advertiserRepository, profileRepository, passwordEncoder);
    }

    @Test
    void createdAdvertiserIsPending() {
        when(profileRepository.existsByEmail("acme@mail.com")).thenReturn(false);
        when(advertiserRepository.save(any(Advertiser.class))).thenAnswer(inv -> inv.getArgument(0));

        Advertiser created = advertiserService.creaAdvertiser(request);

        assertThat(created.getStatus()).isEqualTo(ProfileStatus.PENDING);
        assertThat(created.getEmail()).isEqualTo("acme@mail.com");
    }

    @Test
    void passwordIsStoredHashedNeverInClear() {
        when(profileRepository.existsByEmail("acme@mail.com")).thenReturn(false);
        when(advertiserRepository.save(any(Advertiser.class))).thenAnswer(inv -> inv.getArgument(0));

        Advertiser created = advertiserService.creaAdvertiser(request);

        assertThat(created.getPassword())
                .isNotEqualTo(RAW_PASSWORD)          // pas en clair
                .startsWith("$2");                   // format BCrypt
        assertThat(passwordEncoder.matches(RAW_PASSWORD, created.getPassword())).isTrue();
        assertThat(passwordEncoder.matches("WrongPassword1", created.getPassword())).isFalse();
    }

    @Test
    void registrationWithUsedEmailIsRefusedAndNothingIsSaved() {
        when(profileRepository.existsByEmail("acme@mail.com")).thenReturn(true);

        assertThatThrownBy(() -> advertiserService.creaAdvertiser(request))
                .isInstanceOf(DuplicateEmailException.class)
                .hasMessageNotContaining("acme@mail.com");   // loi 09-08 : pas d'email dans le message

        verify(advertiserRepository, never()).save(any());
    }

    @Test
    void findingUnknownAdvertiserThrowsNotFound() {
        when(advertiserRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> advertiserService.findById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}