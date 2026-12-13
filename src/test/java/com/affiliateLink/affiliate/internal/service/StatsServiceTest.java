package com.affiliateLink.affiliate.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.affiliateLink.affiliate.internal.dto.CampaignStats;
import com.affiliateLink.affiliate.internal.dto.ParticipationStats;
import com.affiliateLink.affiliate.internal.repository.CampaignStatsRow;
import com.affiliateLink.affiliate.internal.repository.CommissionRepository;
import com.affiliateLink.affiliate.internal.repository.ParticipationStatsRow;
import com.affiliateLink.affiliate.internal.repository.StatsRepository;
import com.affiliateLink.affiliate.internal.service.impliments.StatsServiceImpl;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.common.ResourceNotFoundException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class StatsServiceTest {

    private static final long AMINE = 12L;
    private static final long SALMA = 3L;
    private static final int MAX = 100;

    @Mock
    StatsRepository statsRepository;
    @Mock
    OfferApi offerApi;

    private StatsServiceImpl service;
    @Mock
    CommissionRepository commissionRepository;

    @BeforeEach
    void setUp() {
        // service = new StatsServiceImpl(statsRepository, offerApi, MAX);
        service = new StatsServiceImpl(statsRepository, commissionRepository, offerApi, MAX);
    }

    // ---------- taille maximale et tri ----------

    @Test
    void aPageLargerThanTheMaximumIsCapped() {
        when(statsRepository.participationStats(eq(AMINE), any())).thenReturn(Page.empty());

        service.forPublisher(AMINE, PageRequest.of(0, 5_000));

        assertThat(requestedPage().getPageSize()).isEqualTo(MAX);
    }

    @Test
    void theRequestedSortIsIgnored() {
        when(statsRepository.participationStats(eq(AMINE), any())).thenReturn(Page.empty());

        service.forPublisher(AMINE, PageRequest.of(2, 20, Sort.by("clicks")));

        Pageable used = requestedPage();
        assertThat(used.getSort().isUnsorted()).isTrue();
        assertThat(used.getPageNumber()).isEqualTo(2);
        assertThat(used.getPageSize()).isEqualTo(20);
    }

    // ---------- publisher ----------

    @Test
    void thePublisherGetsHisStatsWithThePageInformation() {
        ParticipationStatsRow amine = amineRow(); // stubbings de la projection terminés d'abord
        when(statsRepository.participationStats(eq(AMINE), any()))
                .thenReturn(new PageImpl<>(List.of(amine), PageRequest.of(0, 1), 2));

        Page<ParticipationStats> page = service.forPublisher(AMINE, PageRequest.of(0, 1));

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0).clicks()).isEqualTo(3);
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getTotalPages()).isEqualTo(2);
    }

    // ---------- advertiser ----------

    @Test
    void anAdvertiserWithoutCampaignNeverQueriesTheStats() {
        when(offerApi.campaignsOf(eq(SALMA), any())).thenReturn(Page.empty());

        Page<CampaignStats> page = service.forAdvertiser(SALMA, PageRequest.of(0, 20));

        assertThat(page.getContent()).isEmpty();
        verifyNoInteractions(statsRepository); // jamais de IN ()
    }

    @Test
    void everyCampaignOfThePageAppearsInItsOrderEvenWithoutActivity() {
        CampaignInfo cremeSolaire = campaign(7L, "1000.00");
        CampaignInfo nouvelle = campaign(9L, "500.00");
        when(offerApi.campaignsOf(eq(SALMA), any()))
                .thenReturn(new PageImpl<>(List.of(nouvelle, cremeSolaire), PageRequest.of(0, 20), 2));
        
        CampaignStatsRow cremeSolaireStats = cremeSolaireRow();
        when(statsRepository.campaignStats(List.of(9L, 7L))).thenReturn(List.of(cremeSolaireStats));

        List<CampaignStats> stats = service.forAdvertiser(SALMA, PageRequest.of(0, 20)).getContent();

        assertThat(stats).extracting(CampaignStats::campaignId).containsExactly(9L, 7L); // ordre d'offer
        assertThat(stats.get(0).clicks()).isZero(); // sans activité
        assertThat(stats.get(0).budgetTotal()).isEqualByComparingTo("500.00");
        assertThat(stats.get(1).clicks()).isEqualTo(3);
        assertThat(stats.get(1).budgetEngaged()).isEqualByComparingTo("50.00");
    }

    @Test
    void theCampaignsAreAskedWithTheCappedPage() {
        when(offerApi.campaignsOf(eq(SALMA), any())).thenReturn(Page.empty());

        service.forAdvertiser(SALMA, PageRequest.of(0, 5_000));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(offerApi).campaignsOf(eq(SALMA), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(MAX);
    }

    // ---------- helpers ----------

    private Pageable requestedPage() {
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(statsRepository).participationStats(eq(AMINE), captor.capture());
        return captor.getValue();
    }

    /**
     * Projection simulée : les getters sont stubbés, toStats() (méthode default)
     * s'exécute pour de vrai.
     */
    private static ParticipationStatsRow amineRow() {
        ParticipationStatsRow row = mock(ParticipationStatsRow.class, CALLS_REAL_METHODS);
        when(row.getParticipationId()).thenReturn(1L);
        when(row.getCampaignId()).thenReturn(7L);
        when(row.getCode()).thenReturn("aB3dE5gH7j");
        when(row.getClicks()).thenReturn(3L);
        when(row.getNonBillableClicks()).thenReturn(1L);
        when(row.getConversions()).thenReturn(2L);
        when(row.getValidated()).thenReturn(new BigDecimal("50.00"));
        return row;
    }

    private static CampaignStatsRow cremeSolaireRow() {
        CampaignStatsRow row = mock(CampaignStatsRow.class, CALLS_REAL_METHODS);
        when(row.getCampaignId()).thenReturn(7L);
        when(row.getClicks()).thenReturn(3L);
        when(row.getNonBillableClicks()).thenReturn(1L);
        when(row.getConversions()).thenReturn(2L);
        when(row.getBudgetEngaged()).thenReturn(new BigDecimal("50.00"));
        when(row.getBudgetTotal()).thenReturn(new BigDecimal("1000.00"));
        return row;
    }

    private static CampaignInfo campaign(long id, String budget) {
        return new CampaignInfo(id, 3L, SALMA, "Campagne " + id, LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1),
                new BigDecimal(budget), "CPA_FIXED", new BigDecimal("50.00"), "ACTIVE", "https://shop.ma");
    }

    @Test
    void anUnpagedRequestGetsOnePageOfMaximumSize() {
        when(statsRepository.participationStats(eq(AMINE), any())).thenReturn(Page.empty());

        service.forPublisher(AMINE, Pageable.unpaged());

        assertThat(requestedPage().getPageNumber()).isZero();
        assertThat(requestedPage().getPageSize()).isEqualTo(MAX);
    }

    @Test
    void theCommissionsListIsCappedToo() {
        when(commissionRepository.commissionsOfPublisher(eq(AMINE), any())).thenReturn(Page.empty());

        service.commissionsOf(AMINE, PageRequest.of(0, 5_000, Sort.by("amount")));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(commissionRepository).commissionsOfPublisher(eq(AMINE), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(MAX);
        assertThat(captor.getValue().getSort().isUnsorted()).isTrue();
    }

    // ---------- détail d'une campagne ----------

    @Test
    void aCampaignWithoutParticipationHasZerosAndItsBudget() {
        when(offerApi.getCampaign(7L)).thenReturn(Optional.of(campaign(7L, "1000.00")));
        when(statsRepository.campaignStats(List.of(7L))).thenReturn(List.of());

        CampaignStats stats = service.forCampaign(7L);

        assertThat(stats.clicks()).isZero();
        assertThat(stats.budgetTotal()).isEqualByComparingTo("1000.00");
        assertThat(stats.budgetRemaining()).isEqualByComparingTo("1000.00");
    }

    @Test
    void anUnknownCampaignIsNotFound() {
        when(offerApi.getCampaign(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.forCampaign(99L)).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(statsRepository);
    }
}