package com.affiliateLink.offer.internal.listener;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.affiliateLink.offer.CampagneMiseEnPause;
import com.affiliateLink.offer.internal.entity.Campaign;
import com.affiliateLink.offer.internal.entity.CampaignStatus;
import com.affiliateLink.offer.internal.entity.PayoutModel;
import com.affiliateLink.offer.internal.metrics.OfferMetrics;
import com.affiliateLink.offer.internal.repository.CampaignRepository;
import com.affiliateLink.offer.internal.service.CampaignLifecycle;
import com.affiliateLink.profile.ProfileSuspended;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
class ProfileSuspendedListenerTest {

    @Mock
    CampaignRepository campaignRepository;
    @Mock
    ApplicationEventPublisher events;
    ProfileSuspendedListener listener;

    @BeforeEach
    void setUp() {
        listener = new ProfileSuspendedListener(campaignRepository, new CampaignLifecycle(events, new OfferMetrics(new SimpleMeterRegistry())));
    }

    private Campaign activeCampaign(long id) {
        Campaign c = new Campaign("C", LocalDate.now(), LocalDate.now().plusDays(10),
                BigDecimal.valueOf(100), PayoutModel.CPC, BigDecimal.valueOf(2));
        c.activate();
        ReflectionTestUtils.setField(c, "id", id); // l'événement publié exige un id
        return c;
    }

    @Test
    void pausesAllActiveCampaignsOfTheSuspendedAdvertiser() {
        Campaign first = activeCampaign(1L);
        Campaign second = activeCampaign(2L);
        when(campaignRepository.findByOfferAdvertiserIdAndStatus(7L, CampaignStatus.ACTIVE))
                .thenReturn(List.of(first, second));

        listener.on(new ProfileSuspended(7L));

        assertEquals(CampaignStatus.PAUSED, first.getStatus());
        assertEquals(CampaignStatus.PAUSED, second.getStatus());
        verify(events, times(2)).publishEvent(any(CampagneMiseEnPause.class));
    }

    @Test
    void doesNothingWhenAdvertiserHasNoActiveCampaign() {
        // Given
        when(campaignRepository.findByOfferAdvertiserIdAndStatus(7L, CampaignStatus.ACTIVE))
                .thenReturn(List.of());

        // When
        listener.on(new ProfileSuspended(7L));

        // Then : le repository a été interrogé une fois, et rien d'autre (aucun save)
        verify(campaignRepository).findByOfferAdvertiserIdAndStatus(7L, CampaignStatus.ACTIVE);
        verifyNoMoreInteractions(campaignRepository);
        verifyNoInteractions(events);
    }

    @Test
    void theSameEventReceivedTwiceIsHarmless() {
        Campaign campaign = activeCampaign(1L);
        when(campaignRepository.findByOfferAdvertiserIdAndStatus(7L, CampaignStatus.ACTIVE))
                .thenReturn(List.of(campaign)) // 1er passage : la campagne est ACTIVE
                .thenReturn(List.of()); // 2e passage : elle est déjà PAUSED, la requête ne la renvoie plus

        listener.on(new ProfileSuspended(7L));
        assertDoesNotThrow(() -> listener.on(new ProfileSuspended(7L)));

        assertEquals(CampaignStatus.PAUSED, campaign.getStatus());
    }
}