package com.affiliateLink.offer.internal.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.affiliateLink.common.InvalidStatusTransitionException;
import com.affiliateLink.offer.CampagneMiseEnPause;
import com.affiliateLink.offer.CampagneMiseEnPause.Motif;
import com.affiliateLink.offer.internal.entity.Campaign;
import com.affiliateLink.offer.internal.entity.CampaignStatus;
import com.affiliateLink.offer.internal.entity.PayoutModel;
import com.affiliateLink.offer.internal.metrics.OfferMetrics;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
class CampaignLifecycleTest {

    @Spy OfferMetrics metrics = new OfferMetrics(new SimpleMeterRegistry());
    @Mock ApplicationEventPublisher events;
    @InjectMocks CampaignLifecycle lifecycle;

    @Test
    void pausingAnActiveCampaignPublishesCampagneMiseEnPause() {
        Campaign campaign = activeCampaign(7L);

        lifecycle.pause(campaign, Motif.BUDGET_EPUISE);

        assertEquals(CampaignStatus.PAUSED, campaign.getStatus());
        verify(events).publishEvent(new CampagneMiseEnPause(7L, "PAUSED", Motif.BUDGET_EPUISE));
    }

    @Test
    void endingACampaignPublishesItWithStatusEnded() {
        Campaign campaign = activeCampaign(7L);

        lifecycle.end(campaign, Motif.MANUEL);

        assertEquals(CampaignStatus.ENDED, campaign.getStatus());
        verify(events).publishEvent(new CampagneMiseEnPause(7L, "ENDED", Motif.MANUEL));
    }

    @Test
    void aRefusedTransitionPublishesNothing() {
        Campaign campaign = activeCampaign(7L);
        campaign.pause();   // déjà en pause, sans passer par lifecycle

        assertThrows(InvalidStatusTransitionException.class,
                () -> lifecycle.pause(campaign, Motif.MANUEL));
        verifyNoInteractions(events);
    }

    private static Campaign activeCampaign(long id) {
        Campaign campaign = new Campaign("Sérum éclat", LocalDate.now(), LocalDate.now().plusDays(30),
                new BigDecimal("1000.00"), PayoutModel.CPC, new BigDecimal("2.00"));
        campaign.activate();
        ReflectionTestUtils.setField(campaign, "id", id);
        return campaign;
    }
}