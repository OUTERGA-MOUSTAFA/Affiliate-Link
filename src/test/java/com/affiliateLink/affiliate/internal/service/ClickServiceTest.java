package com.affiliateLink.affiliate.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.affiliateLink.affiliate.internal.entity.Click;
import com.affiliateLink.affiliate.internal.entity.Commission;
import com.affiliateLink.affiliate.internal.entity.Participation;
import com.affiliateLink.affiliate.internal.metrics.AffiliateMetrics;
import com.affiliateLink.affiliate.internal.repository.ClickRepository;
import com.affiliateLink.affiliate.internal.repository.ParticipationRepository;
import com.affiliateLink.affiliate.internal.service.impliments.ClickServiceImpl;
import com.affiliateLink.affiliate.internal.service.support.BillableClickPolicy;
import com.affiliateLink.affiliate.internal.service.support.CommissionRecorder;
import com.affiliateLink.affiliate.internal.service.support.IpHasher;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
class ClickServiceTest {

    private static final String CODE = "aB3dE5gH7j";
    private static final String IP = "196.200.10.1";
    private static final String HASH = "a".repeat(64);
    private static final UUID CLICK_ID = UUID.fromString("3f1c9a2e-7b4d-4c1a-9e2f-5d6a7b8c9d0e");
    private static final ZoneId ZONE = ZoneId.of("Africa/Casablanca");
    private static final Instant INSTANT = Instant.parse("2026-12-08T12:00:00Z");
    private static final LocalDateTime NOW = LocalDateTime.ofInstant(INSTANT, ZONE);

    @Mock ParticipationRepository participationRepository;
    @Mock ClickRepository clickRepository;
    @Mock OfferApi offerApi;
    @Mock IpHasher ipHasher;
    @Mock BillableClickPolicy billableClickPolicy;
    @Mock CommissionRecorder commissionRecorder;

    private ClickServiceImpl clickService;
    private Participation participation;

    @BeforeEach
    void setUp() {
        clickService = new ClickServiceImpl(participationRepository, clickRepository, offerApi, ipHasher,
                billableClickPolicy, Clock.fixed(INSTANT, ZONE), commissionRecorder, new AffiliateMetrics(new SimpleMeterRegistry()));
        participation = new Participation(7L, 12L, CODE);
        ReflectionTestUtils.setField(participation, "id", 1L);
        
    }

    // ---------- cas nominal ----------

    @Test
    void aBillableClickIsSavedAndRedirectsWithItsId() {
        givenAnActiveLinkAndCampaign("https://salma-cosmetics.ma/creme-solaire");
        when(billableClickPolicy.isBillable(1L, HASH, NOW)).thenReturn(true);

        URI redirect = clickService.registerClick(CODE, IP);

        ArgumentCaptor<Click> saved = ArgumentCaptor.forClass(Click.class);
        verify(clickRepository).save(saved.capture());
        assertThat(saved.getValue().getParticipationId()).isEqualTo(1L);
        assertThat(saved.getValue().getIpHash()).isEqualTo(HASH);
        assertThat(saved.getValue().isBillable()).isTrue();
        assertThat(saved.getValue().getCreatedAt()).isEqualTo(NOW);
        assertThat(redirect).hasToString("https://salma-cosmetics.ma/creme-solaire?aff_click_id=" + CLICK_ID);
    }

    @Test
    void aRepeatedClickIsSavedAsNotBillableAndStillRedirects() {
        givenAnActiveLinkAndCampaign("https://salma-cosmetics.ma/creme-solaire");
        when(billableClickPolicy.isBillable(1L, HASH, NOW)).thenReturn(false);

        URI redirect = clickService.registerClick(CODE, IP);

        ArgumentCaptor<Click> saved = ArgumentCaptor.forClass(Click.class);
        verify(clickRepository).save(saved.capture());
        assertThat(saved.getValue().isBillable()).isFalse();
        assertThat(redirect.getQuery()).isEqualTo("aff_click_id=" + CLICK_ID);
    }

    @Test
    void aLandingUrlWithParametersKeepsThem() {
        givenAnActiveLinkAndCampaign("https://salma-cosmetics.ma/creme?utm_source=affiliatelink");
        when(billableClickPolicy.isBillable(1L, HASH, NOW)).thenReturn(true);

        URI redirect = clickService.registerClick(CODE, IP);

        assertThat(redirect).hasToString(
                "https://salma-cosmetics.ma/creme?utm_source=affiliatelink&aff_click_id=" + CLICK_ID);
    }

    @Test
    void aLandingUrlWithAccentsIsEncodedInsteadOfFailing() {
        givenAnActiveLinkAndCampaign("https://salma-cosmetics.ma/crème-solaire");
        when(billableClickPolicy.isBillable(1L, HASH, NOW)).thenReturn(true);

        URI redirect = clickService.registerClick(CODE, IP);

        // l'en-tête Location est écrit avec toASCIIString() (HttpHeaders.setLocation)
        assertThat(redirect.toASCIIString()).isEqualTo(
                "https://salma-cosmetics.ma/cr%C3%A8me-solaire?aff_click_id=" + CLICK_ID);
    }

    // ---------- refus : 404, aucun clic ----------

    @Test
    void anUnknownOrInactiveCodeIsNotFoundAndNothingIsSaved() {
        when(participationRepository.findByCodeAndActiveTrue("inconnu00")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> clickService.registerClick("inconnu00", IP))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Lien introuvable");
        verifyNoInteractions(offerApi, ipHasher, billableClickPolicy, clickRepository);
    }

    @Test
    void aPausedCampaignIsNotFoundAndNothingIsSaved() {
        when(participationRepository.findByCodeAndActiveTrue(CODE)).thenReturn(Optional.of(participation));
        when(offerApi.getCampaign(7L)).thenReturn(Optional.of(campaign("PAUSED", "https://x.ma")));

        assertThatThrownBy(() -> clickService.registerClick(CODE, IP))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(ipHasher, billableClickPolicy, clickRepository);
    }

    @Test
    void aMissingCampaignIsNotFoundAndNothingIsSaved() {
        when(participationRepository.findByCodeAndActiveTrue(CODE)).thenReturn(Optional.of(participation));
        when(offerApi.getCampaign(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> clickService.registerClick(CODE, IP))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(clickRepository);
    }

    // ---------- helpers ----------

    private void givenAnActiveLinkAndCampaign(String landingUrl) {
        when(participationRepository.findByCodeAndActiveTrue(CODE)).thenReturn(Optional.of(participation));
        when(offerApi.getCampaign(7L)).thenReturn(Optional.of(campaign("ACTIVE", landingUrl)));
        when(ipHasher.hash(IP)).thenReturn(HASH);
        when(clickRepository.save(any(Click.class))).thenAnswer(invocation -> {
            Click click = invocation.getArgument(0);
            ReflectionTestUtils.setField(click, "id", CLICK_ID);   // simule l'UUID généré par Hibernate
            return click;
        });
    }

    private CampaignInfo campaign(String status, String landingUrl) {
        return new CampaignInfo(7L, 3L, 20L, "Crème solaire", LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1),
                new BigDecimal("1000.00"), "CPA_FIXED", new BigDecimal("50.00"), status, landingUrl);
    }

    // ---------- CPC : commission du clic facturable ----------

    @Test
    void aBillableCpcClickCreatesACommission() {
        givenAnActiveCpcLink();
        when(billableClickPolicy.isBillable(1L, HASH, NOW)).thenReturn(true);
        when(commissionRecorder.createIfBudgetAllows(any(CampaignInfo.class), eq(1L), eq(CLICK_ID)))
                .thenReturn(Optional.of(mock(Commission.class)));

        clickService.registerClick(CODE, IP);

        verify(commissionRecorder).createIfBudgetAllows(any(CampaignInfo.class), eq(1L), eq(CLICK_ID));
    }

    @Test
    void aRepeatedCpcClickCreatesNoCommission() {
        givenAnActiveCpcLink();
        when(billableClickPolicy.isBillable(1L, HASH, NOW)).thenReturn(false);

        clickService.registerClick(CODE, IP);

        verifyNoInteractions(commissionRecorder);
    }

    @Test
    void aCpcClickWithoutBudgetStillRedirects() {
        givenAnActiveCpcLink();
        when(billableClickPolicy.isBillable(1L, HASH, NOW)).thenReturn(true);
        when(commissionRecorder.createIfBudgetAllows(any(CampaignInfo.class), eq(1L), eq(CLICK_ID)))
                .thenReturn(Optional.empty());

        URI redirect = clickService.registerClick(CODE, IP);

        assertThat(redirect.getQuery()).isEqualTo("aff_click_id=" + CLICK_ID);
        verify(clickRepository).save(any(Click.class));
    }

    private void givenAnActiveCpcLink() {
        when(participationRepository.findByCodeAndActiveTrue(CODE)).thenReturn(Optional.of(participation));
        when(offerApi.getCampaign(7L)).thenReturn(Optional.of(new CampaignInfo(7L, 3L, 20L, "Sérum éclat",
                LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1), new BigDecimal("1000.00"), "CPC",
                new BigDecimal("400.00"), "ACTIVE", "https://shop.ma/serum")));
        when(ipHasher.hash(IP)).thenReturn(HASH);
        when(clickRepository.save(any(Click.class))).thenAnswer(invocation -> {
            Click click = invocation.getArgument(0);
            ReflectionTestUtils.setField(click, "id", CLICK_ID);   // simule l'UUID généré par Hibernate
            return click;
        });
    }
}
