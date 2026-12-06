package com.affiliateLink.profile.internal.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.affiliateLink.common.InvalidStatusTransitionException;
import com.affiliateLink.common.SelfSuspensionException;
import com.affiliateLink.profile.ProfileSuspended;
import com.affiliateLink.profile.internal.entity.Advertiser;
import com.affiliateLink.profile.internal.entity.ProfileStatus;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import com.affiliateLink.profile.internal.security.RefreshTokenService;
import com.affiliateLink.profile.internal.service.impliments.AdminProfileServiceImpl;
@ExtendWith(MockitoExtension.class)
class AdminProfileServiceImplTest {

    @Mock ProfileRepository profileRepository;
    @Mock ApplicationEventPublisher eventPublisher;
    @Mock RefreshTokenService refreshTokenService;
    @InjectMocks AdminProfileServiceImpl service;

    /** Advertiser id=7 dans le statut donné, renvoyé par le repository. */
    private void anAdvertiser(ProfileStatus status) {
        Advertiser advertiser = new Advertiser("acme@test.ma", "{bcrypt}hash", "Acme", "TECH", "https://acme.ma");
        ReflectionTestUtils.setField(advertiser, "id", 7L);
        ReflectionTestUtils.setField(advertiser, "status", status);
        when(profileRepository.findById(7L)).thenReturn(Optional.of(advertiser));
    }

    @Test
    void suspendingRevokesTheRefreshTokensBeforePublishingTheEvent() {
        anAdvertiser(ProfileStatus.ACTIVE);

        service.updateStatus(7L, ProfileStatus.SUSPENDED, 1L);

        InOrder order = inOrder(refreshTokenService, eventPublisher);
        order.verify(refreshTokenService).revokeAll(7L);
        order.verify(eventPublisher).publishEvent(new ProfileSuspended(7L));
    }

        @Test
    void anAdminCannotSuspendHimself() {
        assertThatThrownBy(() -> service.updateStatus(1L, ProfileStatus.SUSPENDED, 1L))
                .isInstanceOf(SelfSuspensionException.class);   

        verify(profileRepository, never()).findById(any());
        verify(refreshTokenService, never()).revokeAll(any());
        verify(eventPublisher, never()).publishEvent(any());
    }
    @Test
    void activatingRevokesNothing() {
        anAdvertiser(ProfileStatus.PENDING);

        service.updateStatus(7L, ProfileStatus.ACTIVE, 1L);

        verify(refreshTokenService, never()).revokeAll(any());
    }

    @Test
    void aRefusedSuspensionRevokesNothingAndPublishesNothing() {
        anAdvertiser(ProfileStatus.PENDING);            // PENDING -> SUSPENDED interdit

        assertThatThrownBy(() -> service.updateStatus(7L, ProfileStatus.SUSPENDED, 1L))
                .isInstanceOf(InvalidStatusTransitionException.class);

        verify(refreshTokenService, never()).revokeAll(any());
        verify(eventPublisher, never()).publishEvent(any());
    }
}