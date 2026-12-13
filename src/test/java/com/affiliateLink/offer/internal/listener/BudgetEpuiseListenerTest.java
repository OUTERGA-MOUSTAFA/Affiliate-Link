package com.affiliateLink.offer.internal.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.affiliateLink.common.BudgetEpuise;
import com.affiliateLink.offer.internal.entity.Campaign;
import com.affiliateLink.offer.internal.entity.CampaignStatus;
import com.affiliateLink.offer.internal.entity.PayoutModel;
import com.affiliateLink.offer.internal.repository.CampaignRepository;

@ExtendWith(MockitoExtension.class)
class BudgetEpuiseListenerTest {

    private static final long SERUM_ECLAT = 7L;

    @Mock CampaignRepository campaignRepository;
    @InjectMocks BudgetEpuiseListener listener;

    @Test
    void anActiveCampaignIsPausedWhenItsBudgetIsExhausted() {
        Campaign serumEclat = activeCampaign();
        when(campaignRepository.findById(SERUM_ECLAT)).thenReturn(Optional.of(serumEclat));

        listener.on(new BudgetEpuise(SERUM_ECLAT));

        assertThat(serumEclat.getStatus()).isEqualTo(CampaignStatus.PAUSED);
    }

    @Test
    void anAlreadyPausedCampaignStaysPausedWithoutError() {
        Campaign serumEclat = activeCampaign();
        serumEclat.pause();
        when(campaignRepository.findById(SERUM_ECLAT)).thenReturn(Optional.of(serumEclat));

        assertThatCode(() -> listener.on(new BudgetEpuise(SERUM_ECLAT))).doesNotThrowAnyException();
        assertThat(serumEclat.getStatus()).isEqualTo(CampaignStatus.PAUSED);
    }

    @Test
    void theSameEventReceivedTwiceIsHarmless() {
        Campaign serumEclat = activeCampaign();
        when(campaignRepository.findById(SERUM_ECLAT)).thenReturn(Optional.of(serumEclat));

        listener.on(new BudgetEpuise(SERUM_ECLAT));
        assertThatCode(() -> listener.on(new BudgetEpuise(SERUM_ECLAT))).doesNotThrowAnyException();

        assertThat(serumEclat.getStatus()).isEqualTo(CampaignStatus.PAUSED);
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
        return campaign;
    }
}