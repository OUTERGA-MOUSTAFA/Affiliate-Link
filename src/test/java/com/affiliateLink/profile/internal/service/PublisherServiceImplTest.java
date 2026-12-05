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
import com.affiliateLink.offer.internal.entity.Niche;
import com.affiliateLink.profile.internal.dto.PublisherCreateRequest;
import com.affiliateLink.profile.internal.entity.ProfileStatus;
import com.affiliateLink.profile.internal.entity.Publisher;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import com.affiliateLink.profile.internal.repository.PublisherRepository;
import com.affiliateLink.profile.internal.service.impliments.PublisherServiceImpl;

@ExtendWith(MockitoExtension.class)
class PublisherServiceImplTest {

    private static final String RAW_PASSWORD = "Password123!";

    @Mock PublisherRepository publisherRepository;
    @Mock ProfileRepository profileRepository;

    // Vrai BCrypt (pas un mock) : on veut vérifier que le hash est réellement valide
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private PublisherServiceImpl publisherService;

    private final PublisherCreateRequest request = new PublisherCreateRequest(
            "sara@mail.com", RAW_PASSWORD, "Sara", "Alami", Niche.TECH, "bio", "MA");

    @BeforeEach
    void setUp() {
        publisherService = new PublisherServiceImpl(publisherRepository, profileRepository, passwordEncoder);
    }

    @Test
    void createdPublisherIsPending() {
        when(profileRepository.existsByEmail("sara@mail.com")).thenReturn(false);
        when(publisherRepository.save(any(Publisher.class))).thenAnswer(inv -> inv.getArgument(0));

        Publisher created = publisherService.create(request);

        assertThat(created.getStatus()).isEqualTo(ProfileStatus.PENDING);
        assertThat(created.getEmail()).isEqualTo("sara@mail.com");
        assertThat(created.getFirstName()).isEqualTo("Sara");
        assertThat(created.getNiche()).isEqualTo(Niche.TECH);
    }

    @Test
    void passwordIsStoredHashedNeverInClear() {
        when(profileRepository.existsByEmail("sara@mail.com")).thenReturn(false);
        when(publisherRepository.save(any(Publisher.class))).thenAnswer(inv -> inv.getArgument(0));

        Publisher created = publisherService.create(request);

        assertThat(created.getPassword())
                .isNotEqualTo(RAW_PASSWORD)          // pas en clair
                .startsWith("$2");                   // format BCrypt
        assertThat(passwordEncoder.matches(RAW_PASSWORD, created.getPassword())).isTrue();
        assertThat(passwordEncoder.matches("WrongPassword1", created.getPassword())).isFalse();
    }

    @Test
    void registrationWithUsedEmailIsRefusedAndNothingIsSaved() {
        when(profileRepository.existsByEmail("sara@mail.com")).thenReturn(true);

        assertThatThrownBy(() -> publisherService.create(request))
                .isInstanceOf(DuplicateEmailException.class)
                .hasMessageNotContaining("sara@mail.com");   // loi 09-08 : pas d'email dans le message

        verify(publisherRepository, never()).save(any());
    }

    @Test
    void findingUnknownPublisherThrowsNotFound() {
        when(publisherRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> publisherService.findById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
