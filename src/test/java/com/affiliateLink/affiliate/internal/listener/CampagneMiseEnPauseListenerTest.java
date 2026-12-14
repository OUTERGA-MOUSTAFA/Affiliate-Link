package com.affiliateLink.affiliate.internal.listener;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.affiliateLink.affiliate.internal.repository.ParticipationRepository;
import com.affiliateLink.offer.CampagneMiseEnPause;
import com.affiliateLink.offer.CampagneMiseEnPause.Motif;

@ExtendWith(MockitoExtension.class)
class CampagneMiseEnPauseListenerTest {

    private static final long SERUM_ECLAT = 7L;

    @Mock ParticipationRepository participationRepository;
    @InjectMocks CampagneMiseEnPauseListener listener;

    @Test
    void aPausedCampaignDeactivatesItsParticipationsInOneQuery() {
        when(participationRepository.deactivateAllByCampaignId(SERUM_ECLAT)).thenReturn(3);

        listener.on(new CampagneMiseEnPause(SERUM_ECLAT, "PAUSED", Motif.BUDGET_EPUISE));

        verify(participationRepository).deactivateAllByCampaignId(SERUM_ECLAT);
        verifyNoMoreInteractions(participationRepository);   // pas de findAll + boucle
    }

    @Test
    void anArchivedCampaignIsHandledTheSameWay() {
        listener.on(new CampagneMiseEnPause(SERUM_ECLAT, "ENDED", Motif.MANUEL));

        verify(participationRepository).deactivateAllByCampaignId(SERUM_ECLAT);
    }

    @Test
    void aReplayedEventThatChangesNothingDoesNotFail() {
        when(participationRepository.deactivateAllByCampaignId(SERUM_ECLAT)).thenReturn(0);

        assertThatCode(() -> listener.on(new CampagneMiseEnPause(SERUM_ECLAT, "PAUSED", Motif.MANUEL)))
                .doesNotThrowAnyException();
    }
}