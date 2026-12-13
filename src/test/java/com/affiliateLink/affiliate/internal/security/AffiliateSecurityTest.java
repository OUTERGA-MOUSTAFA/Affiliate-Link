package com.affiliateLink.affiliate.internal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.affiliateLink.affiliate.internal.entity.Commission;
import com.affiliateLink.affiliate.internal.entity.Participation;
import com.affiliateLink.affiliate.internal.repository.CommissionRepository;
import com.affiliateLink.affiliate.internal.repository.ParticipationRepository;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.Role;

@ExtendWith(MockitoExtension.class)
class AffiliateSecurityTest {

    private static final long COMMISSION_ID = 15L;
    private static final long PARTICIPATION_ID = 1L;
    private static final long CREME_SOLAIRE = 7L;
    private static final CurrentProfile SALMA = new CurrentProfile(3L, Role.ADVERTISER);
    private static final CurrentProfile KARIM = new CurrentProfile(4L, Role.ADVERTISER);

    @Mock CommissionRepository commissionRepository;
    @Mock ParticipationRepository participationRepository;
    @Mock OfferApi offerApi;
    @InjectMocks AffiliateSecurity affiliateSecurity;

    @Test
    void withoutAnAuthenticatedProfileTheAnswerIsNoAndTheDatabaseIsNotQueried() {
        assertThat(affiliateSecurity.isCommissionOwner(COMMISSION_ID, null)).isFalse();
        assertThat(affiliateSecurity.isCommissionOwner(null, SALMA)).isFalse();

        verifyNoInteractions(commissionRepository, participationRepository, offerApi);
    }

    @Test
    void salmaOwnsTheCommissionOfHerCampaign() {
        givenTheCommissionOfCremeSolaire();

        assertThat(affiliateSecurity.isCommissionOwner(COMMISSION_ID, SALMA)).isTrue();
    }

    @Test
    void karimDoesNotOwnACommissionOfSalmasCampaign() {
        givenTheCommissionOfCremeSolaire();

        assertThat(affiliateSecurity.isCommissionOwner(COMMISSION_ID, KARIM)).isFalse();
    }

    @Test
    void anUnknownCommissionIsLetThroughSoThatTheServiceAnswers404() {
        when(commissionRepository.findById(COMMISSION_ID)).thenReturn(Optional.empty());

        assertThat(affiliateSecurity.isCommissionOwner(COMMISSION_ID, KARIM)).isTrue();
        verifyNoInteractions(participationRepository, offerApi);
    }

    @Test
    void aMissingParticipationIsRefused() {
        when(commissionRepository.findById(COMMISSION_ID)).thenReturn(Optional.of(commission()));
        when(participationRepository.findById(PARTICIPATION_ID)).thenReturn(Optional.empty());

        assertThat(affiliateSecurity.isCommissionOwner(COMMISSION_ID, SALMA)).isFalse();
        verifyNoInteractions(offerApi);
    }

    @Test
    void aMissingCampaignIsRefused() {
        when(commissionRepository.findById(COMMISSION_ID)).thenReturn(Optional.of(commission()));
        when(participationRepository.findById(PARTICIPATION_ID))
                .thenReturn(Optional.of(new Participation(CREME_SOLAIRE, 12L, "aB3dE5gH7j")));
        when(offerApi.getCampaign(CREME_SOLAIRE)).thenReturn(Optional.empty());

        assertThat(affiliateSecurity.isCommissionOwner(COMMISSION_ID, SALMA)).isFalse();
    }

    // ---------- helpers ----------

    /** Commission de 50 MAD d'Amine (participation 1) sur « Crème solaire », campagne de Salma. */
    private void givenTheCommissionOfCremeSolaire() {
        when(commissionRepository.findById(COMMISSION_ID)).thenReturn(Optional.of(commission()));
        when(participationRepository.findById(PARTICIPATION_ID))
                .thenReturn(Optional.of(new Participation(CREME_SOLAIRE, 12L, "aB3dE5gH7j")));
        when(offerApi.getCampaign(CREME_SOLAIRE)).thenReturn(Optional.of(campaignOf(SALMA.id())));
    }

    private static Commission commission() {
        return new Commission(PARTICIPATION_ID, UUID.randomUUID(), 42L, new BigDecimal("50.00"),
                LocalDateTime.of(2026, 12, 11, 12, 0));
    }

    private static CampaignInfo campaignOf(long advertiserId) {
        return new CampaignInfo(CREME_SOLAIRE, 3L, advertiserId, "Crème solaire", LocalDate.of(2026, 12, 1),
                LocalDate.of(2027, 1, 1), new BigDecimal("1000.00"), "CPA_FIXED", new BigDecimal("50.00"),
                "ACTIVE", "https://shop.ma/creme");
    }


        // ---------- isCampaignOwner (détail d'une campagne) ----------

    @Test
    void salmaOwnsHerCampaign() {
        when(offerApi.getCampaign(CREME_SOLAIRE)).thenReturn(Optional.of(campaignOf(SALMA.id())));

        assertThat(affiliateSecurity.isCampaignOwner(CREME_SOLAIRE, SALMA)).isTrue();
    }

    @Test
    void karimDoesNotOwnSalmasCampaign() {
        when(offerApi.getCampaign(CREME_SOLAIRE)).thenReturn(Optional.of(campaignOf(SALMA.id())));

        assertThat(affiliateSecurity.isCampaignOwner(CREME_SOLAIRE, KARIM)).isFalse();
    }

    @Test
    void anUnknownCampaignIsLetThroughSoThatTheServiceAnswers404() {
        when(offerApi.getCampaign(99L)).thenReturn(Optional.empty());

        assertThat(affiliateSecurity.isCampaignOwner(99L, KARIM)).isTrue();
    }

    @Test
    void withoutCampaignOrProfileTheAnswerIsNo() {
        assertThat(affiliateSecurity.isCampaignOwner(null, SALMA)).isFalse();
        assertThat(affiliateSecurity.isCampaignOwner(CREME_SOLAIRE, null)).isFalse();

        verifyNoInteractions(offerApi);
    }
}