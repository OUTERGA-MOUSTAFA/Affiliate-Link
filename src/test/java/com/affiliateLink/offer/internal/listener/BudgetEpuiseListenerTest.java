package com.affiliateLink.offer.internal.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.affiliateLink.common.BudgetEpuise;
import com.affiliateLink.offer.CampagneMiseEnPause;
import com.affiliateLink.offer.internal.entity.Campaign;
import com.affiliateLink.offer.internal.entity.CampaignStatus;
import com.affiliateLink.offer.internal.entity.PayoutModel;
import com.affiliateLink.offer.internal.metrics.OfferMetrics;
import com.affiliateLink.offer.internal.repository.CampaignRepository;
import com.affiliateLink.offer.internal.service.CampaignLifecycle;
import com.affiliateLink.offer.internal.service.impliments.CampaignServiceImpl;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
class BudgetEpuiseListenerTest {

    private static final long SERUM_ECLAT = 7L;

    @Mock
    CampaignRepository campaignRepository;
    @Mock
    ApplicationEventPublisher events;
    BudgetEpuiseListener listener;

    @BeforeEach
    void setUp() {
        // vrai CampaignLifecycle : on vérifie à la fois le statut et l'événement publié
        listener = new BudgetEpuiseListener(campaignRepository, new CampaignLifecycle(events, new OfferMetrics(new SimpleMeterRegistry())));
    }

    @Test
    void anActiveCampaignIsPausedWhenItsBudgetIsExhausted() {
        Campaign serumEclat = activeCampaign();
        when(campaignRepository.findById(SERUM_ECLAT)).thenReturn(Optional.of(serumEclat));

        listener.on(new BudgetEpuise(SERUM_ECLAT));

        assertThat(serumEclat.getStatus()).isEqualTo(CampaignStatus.PAUSED);
        verify(events).publishEvent(any(CampagneMiseEnPause.class));
    }

    @Test
    void anAlreadyPausedCampaignStaysPausedWithoutError() {
        Campaign serumEclat = activeCampaign();
        serumEclat.pause();
        when(campaignRepository.findById(SERUM_ECLAT)).thenReturn(Optional.of(serumEclat));

        assertThatCode(() -> listener.on(new BudgetEpuise(SERUM_ECLAT))).doesNotThrowAnyException();
        assertThat(serumEclat.getStatus()).isEqualTo(CampaignStatus.PAUSED);
        verifyNoInteractions(events);
    }

    @Test
    void theSameEventReceivedTwiceIsHarmless() {
        Campaign serumEclat = activeCampaign();
        when(campaignRepository.findById(SERUM_ECLAT)).thenReturn(Optional.of(serumEclat));

        listener.on(new BudgetEpuise(SERUM_ECLAT));
        assertThatCode(() -> listener.on(new BudgetEpuise(SERUM_ECLAT))).doesNotThrowAnyException();

        assertThat(serumEclat.getStatus()).isEqualTo(CampaignStatus.PAUSED);

        verify(events, times(1)).publishEvent(any(CampagneMiseEnPause.class)); // ← مرة وحدة رغم جوج événements
    }

    @Test
    void anEndedCampaignIsNotTouched() {
        Campaign serumEclat = activeCampaign();
        serumEclat.end();
        when(campaignRepository.findById(SERUM_ECLAT)).thenReturn(Optional.of(serumEclat));

        listener.on(new BudgetEpuise(SERUM_ECLAT));

        assertThat(serumEclat.getStatus()).isEqualTo(CampaignStatus.ENDED);
    }

    @Test
    void anUnknownCampaignIsIgnoredWithoutError() {
        when(campaignRepository.findById(SERUM_ECLAT)).thenReturn(Optional.empty());

        assertThatCode(() -> listener.on(new BudgetEpuise(SERUM_ECLAT))).doesNotThrowAnyException();
    }

    private static Campaign activeCampaign() {
        Campaign campaign = new Campaign("Sérum éclat", LocalDate.now(), LocalDate.now().plusDays(30),
                new BigDecimal("1000.00"), PayoutModel.CPC, new BigDecimal("400.00"));
        campaign.activate();
        ReflectionTestUtils.setField(campaign, "id", SERUM_ECLAT); // l'événement publié exige un id
        return campaign;
    }
}