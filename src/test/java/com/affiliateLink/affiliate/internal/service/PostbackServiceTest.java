package com.affiliateLink.affiliate.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import com.affiliateLink.affiliate.internal.config.AffiliateProperties;
import com.affiliateLink.affiliate.internal.dto.PostbackRequest;
import com.affiliateLink.affiliate.internal.entity.Click;
import com.affiliateLink.affiliate.internal.entity.Conversion;
import com.affiliateLink.affiliate.internal.entity.ConversionType;
import com.affiliateLink.affiliate.internal.entity.Participation;
import com.affiliateLink.affiliate.internal.metrics.AffiliateMetrics;
import com.affiliateLink.affiliate.internal.repository.ClickRepository;
import com.affiliateLink.affiliate.internal.repository.ConversionRepository;
import com.affiliateLink.affiliate.internal.repository.ParticipationRepository;
import com.affiliateLink.affiliate.internal.service.impliments.PostbackServiceImpl;
import com.affiliateLink.affiliate.internal.service.support.CommissionRecorder;
import com.affiliateLink.common.ConflictException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
class PostbackServiceTest {

    private static final long SALMA = 20L;
    private static final UUID CLICK_ID = UUID.fromString("3f1c9a2e-7b4d-4c1a-9e2f-5d6a7b8c9d0e");
    private static final ZoneId ZONE = ZoneId.of("Africa/Casablanca");
    private static final Instant INSTANT = Instant.parse("2026-12-09T12:00:00Z");
    private static final PostbackRequest CMD_1001 = new PostbackRequest(CLICK_ID, "CMD-1001", ConversionType.SALE);
    private static final long CREME_SOLAIRE = 7L; // campagne CPA de Salma
    private static final long BASKETS = 8L; // campagne de Karim
    private static final Duration THIRTY_DAYS = Duration.ofDays(30);
    private static final LocalDateTime NOW = LocalDateTime.ofInstant(INSTANT, ZONE);
    private static final long KARIM = 21L;

    @Mock
    ClickRepository clickRepository;
    @Mock
    ParticipationRepository participationRepository;
    @Mock
    OfferApi offerApi;
    @Mock
    ConversionRepository conversionRepository;
    @Mock
    CommissionRecorder commissionRecorder;
    private PostbackServiceImpl postbackService;

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    @BeforeEach
    void setUp() {
        postbackService = new PostbackServiceImpl(conversionRepository, clickRepository, participationRepository,
                offerApi, commissionRecorder, Clock.fixed(INSTANT, ZONE),
                new AffiliateProperties("non-utilisé-ici", Duration.ofMinutes(10), THIRTY_DAYS),
                new AffiliateMetrics(registry));
    }

    @Test
    void aNewDeclarationCreatesAConversion() {
        givenNothingDeclaredYet(SALMA);
        givenSalmasCpaClick(Duration.ofDays(1));
        when(conversionRepository.saveAndFlush(any(Conversion.class))).thenAnswer(invocation -> {
            Conversion conversion = invocation.getArgument(0);
            ReflectionTestUtils.setField(conversion, "id", 1L);
            return conversion;
        });

        PostbackResult result = postbackService.declare(SALMA, CMD_1001);

        ArgumentCaptor<Conversion> saved = ArgumentCaptor.forClass(Conversion.class);
        verify(conversionRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getAdvertiserId()).isEqualTo(SALMA);
        assertThat(saved.getValue().getClickId()).isEqualTo(CLICK_ID);
        assertThat(saved.getValue().getOrderId()).isEqualTo("CMD-1001");
        assertThat(saved.getValue().getType()).isEqualTo(ConversionType.SALE);
        assertThat(saved.getValue().getCreatedAt()).isEqualTo(LocalDateTime.ofInstant(INSTANT, ZONE));
        assertThat(result.created()).isTrue();
        assertThat(result.conversion().getId()).isEqualTo(1L);
    }

    @Test
    void aDeclarationSentAgainCreatesNothingAndReturnsTheSameConversion() {
        Conversion existing = new Conversion(CLICK_ID, SALMA, "CMD-1001", ConversionType.SALE, LocalDateTime.now());
        ReflectionTestUtils.setField(existing, "id", 1L);
        when(conversionRepository.findByAdvertiserIdAndOrderId(SALMA, "CMD-1001")).thenReturn(Optional.of(existing));

        PostbackResult result = postbackService.declare(SALMA, CMD_1001);

        assertThat(result.created()).isFalse();
        assertThat(result.conversion()).isSameAs(existing);
        verify(conversionRepository, never()).saveAndFlush(any());
    }

    @Test
    void twoSimultaneousIdenticalDeclarationsEndInAConflictForTheSecond() {
        givenNothingDeclaredYet(SALMA);
        givenSalmasCpaClick(Duration.ofDays(1));
        when(conversionRepository.saveAndFlush(any(Conversion.class)))
                .thenThrow(integrityViolation("uk_affiliate_conversions_advertiser_order"));

        assertThatThrownBy(() -> postbackService.declare(SALMA, CMD_1001))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void anotherIntegrityErrorIsNotHidden() {
        givenNothingDeclaredYet(SALMA);
        givenSalmasCpaClick(Duration.ofDays(1));
        when(conversionRepository.saveAndFlush(any(Conversion.class)))
                .thenThrow(integrityViolation("fk_affiliate_conversions_click"));

        assertThatThrownBy(() -> postbackService.declare(SALMA, CMD_1001))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    /**
     * Comme Spring : DataIntegrityViolationException qui enveloppe l'exception
     * Hibernate et le nom de la contrainte.
     */
    private static DataIntegrityViolationException integrityViolation(String constraint) {
        return new DataIntegrityViolationException("could not execute statement",
                new ConstraintViolationException("could not execute statement", null, constraint));
    }

    // ---------- vérifications métier (scénario 3.3) ----------

    @Test
    void anUnknownClickIsNotFound() {
        givenNothingDeclaredYet(SALMA);
        when(clickRepository.findById(CLICK_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> postbackService.declare(SALMA, CMD_1001))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(conversionRepository, never()).saveAndFlush(any());
    }

    @Test
    void aClickOfAnotherBrandsCampaignIsForbidden() {
        givenNothingDeclaredYet(SALMA);
        givenAClick(BASKETS, KARIM, "CPA_FIXED", Duration.ofDays(1));

        assertThatThrownBy(() -> postbackService.declare(SALMA, CMD_1001))
                .isInstanceOf(AccessDeniedException.class);
        verify(conversionRepository, never()).saveAndFlush(any());
    }

    @Test
    void anotherBrandIsRefusedEvenIfTheClickIsTooOld() {
        givenNothingDeclaredYet(SALMA);
        givenAClick(BASKETS, KARIM, "CPL", Duration.ofDays(45));

        assertThatThrownBy(() -> postbackService.declare(SALMA, CMD_1001))
                .isInstanceOf(AccessDeniedException.class); // 403, pas 409 : rien n'est révélé
    }

    @Test
    void aClickOlderThan30DaysIsRefused() {
        givenNothingDeclaredYet(SALMA);
        givenSalmasCpaClick(Duration.ofDays(31));

        assertThatThrownBy(() -> postbackService.declare(SALMA, CMD_1001))
                .isInstanceOf(ConflictException.class)
                .hasMessage("La fenêtre d'attribution est dépassée");
        verify(conversionRepository, never()).saveAndFlush(any());
    }

    @Test
    void aClickOfExactly30DaysIsStillAccepted() {
        givenNothingDeclaredYet(SALMA);
        givenSalmasCpaClick(THIRTY_DAYS);
        when(conversionRepository.saveAndFlush(any(Conversion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(postbackService.declare(SALMA, CMD_1001).created()).isTrue();
    }

    @Test
    void aLeadOnACpaCampaignIsRefused() {
        givenNothingDeclaredYet(SALMA);
        givenSalmasCpaClick(Duration.ofDays(1));

        assertThatThrownBy(() -> postbackService.declare(SALMA,
                new PostbackRequest(CLICK_ID, "CMD-1001", ConversionType.LEAD)))
                .isInstanceOf(ConflictException.class);
        verify(conversionRepository, never()).saveAndFlush(any());
    }

    @Test
    void anyDeclarationOnACpcCampaignIsRefused() {
        givenNothingDeclaredYet(SALMA);
        givenAClick(CREME_SOLAIRE, SALMA, "CPC", Duration.ofDays(1));

        assertThatThrownBy(() -> postbackService.declare(SALMA, CMD_1001))
                .isInstanceOf(ConflictException.class);
    }

    /**
     * Un clic de « age » sur une campagne de cet advertiser, avec ce modèle de
     * rémunération.
     */
    private void givenAClick(long campaignId, long owner, String payoutModel, Duration age) {
        Click click = new Click(1L, "a".repeat(64), true, NOW.minus(age));
        ReflectionTestUtils.setField(click, "id", CLICK_ID); // simule l'UUID généré par Hibernate
        Participation participation = new Participation(campaignId, 12L, "aB3dE5gH7j");
        when(clickRepository.findById(CLICK_ID)).thenReturn(Optional.of(click));
        when(participationRepository.findById(1L)).thenReturn(Optional.of(participation));
        when(offerApi.getCampaign(campaignId)).thenReturn(Optional.of(campaign(campaignId, owner, payoutModel)));
    }

    private void givenSalmasCpaClick(Duration age) {
        givenAClick(CREME_SOLAIRE, SALMA, "CPA_FIXED", age);
    }

    private void givenNothingDeclaredYet(long advertiserId) {
        when(conversionRepository.findByAdvertiserIdAndOrderId(advertiserId, "CMD-1001")).thenReturn(Optional.empty());
    }

    private static CampaignInfo campaign(long id, long owner, String payoutModel) {
        return new CampaignInfo(id, 3L, owner, "Crème solaire", LocalDate.of(2026, 11, 1), LocalDate.of(2027, 1, 1),
                new BigDecimal("1000.00"), payoutModel, new BigDecimal("50.00"), "ACTIVE", "https://shop.ma/creme");
    }

    @Test
    void aCreatedConversionIsPaidByACommissionInTheSameTransaction() {
        givenNothingDeclaredYet(SALMA);
        givenSalmasCpaClick(Duration.ofDays(1));
        when(conversionRepository.saveAndFlush(any(Conversion.class))).thenAnswer(inv -> {
            Conversion conversion = inv.getArgument(0);
            ReflectionTestUtils.setField(conversion, "id", 99L);
            return conversion;
        });

        postbackService.declare(SALMA, CMD_1001);

        verify(commissionRecorder).create(any(CampaignInfo.class), eq(1L), eq(CLICK_ID), eq(99L));
    }

    @Test
    void anExhaustedBudgetRefusesTheDeclaration() {
        givenNothingDeclaredYet(SALMA);
        givenSalmasCpaClick(Duration.ofDays(1));
        when(conversionRepository.saveAndFlush(any(Conversion.class))).thenAnswer(inv -> inv.getArgument(0));
        when(commissionRecorder.create(any(), any(), any(), any())).thenThrow(new ConflictException("Budget épuisé"));

        assertThatThrownBy(() -> postbackService.declare(SALMA, CMD_1001))
                .isInstanceOf(ConflictException.class).hasMessage("Budget épuisé");
    }

    @Test
    void aClickOlderThanTheWindowIsCountedAsRefusedFenetreDepassee() {
        givenSalmasCpaClick(Duration.ofDays(31));

        assertThatThrownBy(() -> postbackService.declare(SALMA, CMD_1001)).isInstanceOf(ConflictException.class);

        assertThat(registry.get("affiliate.postbacks")
                .tags("resultat", "refuse", "raison", "FENETRE_DEPASSEE").timer().count()).isEqualTo(1);
    }

}
