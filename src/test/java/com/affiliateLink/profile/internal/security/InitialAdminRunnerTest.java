package com.affiliateLink.profile.internal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.affiliateLink.profile.Role;
import com.affiliateLink.profile.internal.entity.Admin;
import com.affiliateLink.profile.internal.entity.Profile;
import com.affiliateLink.profile.internal.entity.ProfileStatus;
import com.affiliateLink.profile.internal.repository.ProfileRepository;

@ExtendWith(MockitoExtension.class)
class InitialAdminRunnerTest {

    private static final String EMAIL = "admin@affiliatelink.ma";
    private static final String PASSWORD = "Admin-Password-2026";

    @Mock ProfileRepository profileRepository;
    @Mock PasswordEncoder passwordEncoder;

    private InitialAdminRunner runner(String email, String password) {
        return new InitialAdminRunner(new InitialAdminProperties(email, password), profileRepository, passwordEncoder);
    }

    @Test
    void createsAnActiveAdminWithAnEncodedPassword() {
        when(profileRepository.existsByEmail(EMAIL)).thenReturn(false);
        when(passwordEncoder.encode(PASSWORD)).thenReturn("{bcrypt}hash");
        when(profileRepository.save(any(Profile.class))).thenAnswer(call -> call.getArgument(0));

        runner(EMAIL, PASSWORD).run(null);

        ArgumentCaptor<Profile> saved = ArgumentCaptor.forClass(Profile.class);
        verify(profileRepository).save(saved.capture());
        assertThat(saved.getValue()).isInstanceOf(Admin.class);
        assertThat(saved.getValue().getRole()).isEqualTo(Role.ADMIN);
        assertThat(saved.getValue().getStatus()).isEqualTo(ProfileStatus.ACTIVE);
        assertThat(saved.getValue().getPassword()).isEqualTo("{bcrypt}hash");   // jamais en clair
    }

    @Test
    void doesNothingWhenTheAdminAlreadyExists() {
        when(profileRepository.existsByEmail(EMAIL)).thenReturn(true);

        runner(EMAIL, PASSWORD).run(null);

        verify(profileRepository, never()).save(any());
    }

    @Test
    void doesNothingWhenTheVariablesAreMissing() {
        runner("", "").run(null);

        verify(profileRepository, never()).existsByEmail(any());
        verify(profileRepository, never()).save(any());
    }

    @Test
    void refusesToStartWithAWeakPassword() {
        when(profileRepository.existsByEmail(EMAIL)).thenReturn(false);

        assertThatThrownBy(() -> runner(EMAIL, "short").run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("short");          // le mot de passe n'apparaît pas dans l'erreur
        verify(profileRepository, never()).save(any());
    }

    @Test
    void neverPrintsTheSecretsInToString() {
        assertThat(new InitialAdminProperties(EMAIL, PASSWORD).toString())
                .doesNotContain(EMAIL).doesNotContain(PASSWORD);
    }
}