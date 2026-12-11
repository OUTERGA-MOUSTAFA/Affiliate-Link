package com.affiliateLink.affiliate.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import com.affiliateLink.affiliate.internal.entity.Participation;
import com.affiliateLink.affiliate.internal.repository.ParticipationRepository;
import com.affiliateLink.affiliate.internal.service.impliments.ParticipationServiceImpl;
import com.affiliateLink.affiliate.internal.service.support.AffiliateCodeGenerator;
import com.affiliateLink.common.ConflictException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.ProfileApi;

@ExtendWith(MockitoExtension.class)
class ParticipationServiceTest {

    private static final Long CAMPAIGN_ID = 7L;
    private static final Long PUBLISHER_ID = 12L;

    @Mock ParticipationRepository participationRepository;
    @Mock ProfileApi profileApi;
    @Mock OfferApi offerApi;
    @Mock AffiliateCodeGenerator codeGenerator;

    @InjectMocks ParticipationServiceImpl participationService;

    // ---------- cas nominal ----------

    @Test
    void anActivePublisherJoinsAnActiveCampaignAndReceivesACode() {
        when(profileApi.isActivePublisher(PUBLISHER_ID)).thenReturn(true);
        when(offerApi.getCampaign(CAMPAIGN_ID)).thenReturn(Optional.of(campaign("ACTIVE")));
        when(participationRepository.existsByCampaignIdAndPublisherId(CAMPAIGN_ID, PUBLISHER_ID)).thenReturn(false);
        when(codeGenerator.next()).thenReturn("aB3dE5gH7j");
        when(participationRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Participation result = participationService.join(CAMPAIGN_ID, PUBLISHER_ID);

        ArgumentCaptor<Participation> saved = ArgumentCaptor.forClass(Participation.class);
        verify(participationRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getCampaignId()).isEqualTo(CAMPAIGN_ID);
        assertThat(saved.getValue().getPublisherId()).isEqualTo(PUBLISHER_ID);
        assertThat(saved.getValue().getCode()).isEqualTo("aB3dE5gH7j");
        assertThat(saved.getValue().isActive()).isTrue();
        assertThat(result).isSameAs(saved.getValue());
    }

    // ---------- refus ----------

    @Test
    void aPublisherWhoIsNotActiveCannotJoin() {
        when(profileApi.isActivePublisher(PUBLISHER_ID)).thenReturn(false);

        assertThatThrownBy(() -> participationService.join(CAMPAIGN_ID, PUBLISHER_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Seul un publisher actif peut participer");
        verifyNoInteractions(offerApi, participationRepository, codeGenerator);
    }

    @Test
    void anUnknownCampaignIsNotFound() {
        when(profileApi.isActivePublisher(PUBLISHER_ID)).thenReturn(true);
        when(offerApi.getCampaign(CAMPAIGN_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> participationService.join(CAMPAIGN_ID, PUBLISHER_ID))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(participationRepository, codeGenerator);
    }

    @Test
    void aPausedCampaignCannotBeJoined() {
        when(profileApi.isActivePublisher(PUBLISHER_ID)).thenReturn(true);
        when(offerApi.getCampaign(CAMPAIGN_ID)).thenReturn(Optional.of(campaign("PAUSED")));

        assertThatThrownBy(() -> participationService.join(CAMPAIGN_ID, PUBLISHER_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessage("La campagne n'est pas active");
        verifyNoInteractions(participationRepository, codeGenerator);
    }

    @Test
    void aPublisherCannotJoinTheSameCampaignTwice() {
        when(profileApi.isActivePublisher(PUBLISHER_ID)).thenReturn(true);
        when(offerApi.getCampaign(CAMPAIGN_ID)).thenReturn(Optional.of(campaign("ACTIVE")));
        when(participationRepository.existsByCampaignIdAndPublisherId(CAMPAIGN_ID, PUBLISHER_ID)).thenReturn(true);

        assertThatThrownBy(() -> participationService.join(CAMPAIGN_ID, PUBLISHER_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Une seule participation par campagne");
        verify(participationRepository, never()).saveAndFlush(any());
    }

    @Test
    void twoSimultaneousJoinsEndInAConflictForTheSecond() {
        when(profileApi.isActivePublisher(PUBLISHER_ID)).thenReturn(true);
        when(offerApi.getCampaign(CAMPAIGN_ID)).thenReturn(Optional.of(campaign("ACTIVE")));
        when(participationRepository.existsByCampaignIdAndPublisherId(CAMPAIGN_ID, PUBLISHER_ID)).thenReturn(false);
        when(codeGenerator.next()).thenReturn("aB3dE5gH7j");
        when(participationRepository.saveAndFlush(any()))
                .thenThrow(new DataIntegrityViolationException("uk_affiliate_participations_campaign_publisher"));

        assertThatThrownBy(() -> participationService.join(CAMPAIGN_ID, PUBLISHER_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Une seule participation par campagne");
    }

    // ---------- helpers ----------

    private CampaignInfo campaign(String status) {
        return new CampaignInfo(CAMPAIGN_ID, 3L, 20L, "Crème solaire", LocalDate.now(),
                LocalDate.now().plusDays(30), new BigDecimal("1000.00"), "CPA_FIXED", new BigDecimal("50.00"),
                status, "https://shop.ma/creme");
    }
}