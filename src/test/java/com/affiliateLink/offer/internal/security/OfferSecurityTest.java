package com.affiliateLink.offer.internal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.affiliateLink.offer.internal.repository.CampaignRepository;
import com.affiliateLink.offer.internal.repository.OfferRepository;
import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.Role;

@ExtendWith(MockitoExtension.class)
class OfferSecurityTest {

    private static final CurrentProfile ADVERTISER_7 = new CurrentProfile(7L, Role.ADVERTISER);

    @Mock
    OfferRepository offerRepository;
    @Mock
    CampaignRepository campaignRepository;
    @InjectMocks
    OfferSecurity offerSecurity;

    // ---------- offres ----------

    @Test
    void withoutAnAuthenticatedProfileTheAnswerIsNoAndTheDatabaseIsNotQueried() {
        assertThat(offerSecurity.isOfferOwner(42L, null)).isFalse();
        assertThat(offerSecurity.isCampaignOwner(3L, null)).isFalse();

        verifyNoInteractions(offerRepository, campaignRepository);
    }

    // ---------- campagnes ----------

    @Test
    void theOwnerOfACampaignIsTheOwnerOfItsOffer() {
        when(campaignRepository.existsById(3L)).thenReturn(true);
        when(campaignRepository.existsByIdAndOfferAdvertiserId(3L, 7L)).thenReturn(true);

        assertThat(offerSecurity.isCampaignOwner(3L, ADVERTISER_7)).isTrue();
    }

    @Test
    void anotherAdvertiserIsNotTheOwnerOfTheCampaign() {
        when(campaignRepository.existsById(3L)).thenReturn(true);
        when(campaignRepository.existsByIdAndOfferAdvertiserId(3L, 7L)).thenReturn(false);

        assertThat(offerSecurity.isCampaignOwner(3L, ADVERTISER_7)).isFalse();
    }

    @Test
    void anUnknownCampaignIsLetThroughSoThatTheServiceAnswers404() {
        when(campaignRepository.existsById(3L)).thenReturn(false);

        assertThat(offerSecurity.isCampaignOwner(3L, ADVERTISER_7)).isTrue();
        verify(campaignRepository, never()).existsByIdAndOfferAdvertiserId(any(), any());
    }

    @Test
    void theOwnerOfAnOfferIsRecognised() {
        when(offerRepository.existsById(42L)).thenReturn(true);
        when(offerRepository.existsByIdAndAdvertiserId(42L, 7L)).thenReturn(true);

        assertThat(offerSecurity.isOfferOwner(42L, ADVERTISER_7)).isTrue();
    }

    @Test
    void anotherAdvertiserIsNotTheOwnerOfTheOffer() {
        when(offerRepository.existsById(42L)).thenReturn(true);
        when(offerRepository.existsByIdAndAdvertiserId(42L, 7L)).thenReturn(false);

        assertThat(offerSecurity.isOfferOwner(42L, ADVERTISER_7)).isFalse();
    }

    @Test
    void anUnknownOfferIsLetThroughSoThatTheServiceAnswers404() {
        when(offerRepository.existsById(42L)).thenReturn(false);

        assertThat(offerSecurity.isOfferOwner(42L, ADVERTISER_7)).isTrue();
        verify(offerRepository, never()).existsByIdAndAdvertiserId(any(), any());
    }
}