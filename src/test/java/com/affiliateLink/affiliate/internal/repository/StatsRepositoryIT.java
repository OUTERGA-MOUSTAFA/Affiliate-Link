package com.affiliateLink.affiliate.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import static org.assertj.core.api.Assertions.tuple;
import com.affiliateLink.PostgresTestConfiguration;
import com.affiliateLink.affiliate.internal.dto.CampaignStats;
import com.affiliateLink.affiliate.internal.dto.ParticipationStats;
import com.affiliateLink.affiliate.internal.dto.PublisherCommission;
import com.affiliateLink.affiliate.internal.entity.Click;
import com.affiliateLink.affiliate.internal.entity.Commission;
import com.affiliateLink.affiliate.internal.entity.CommissionStatus;
import com.affiliateLink.affiliate.internal.entity.Conversion;
import com.affiliateLink.affiliate.internal.entity.ConversionType;
import com.affiliateLink.affiliate.internal.entity.Participation;

import jakarta.persistence.EntityManager;

/**
 * Scénario 6.1 : après 2.1, 2.2, 4.1, 5.1 et 5.2, sur « Crème solaire »
 * (campagne 7) :
 * 3 clics dont 1 non facturable, 2 conversions (CMD-1001 validée, CMD-1002
 * refusée), 50 MAD engagés sur 1 000.
 * Youssef a un clic sur « Baskets » (campagne 8) : il ne doit apparaître ni
 * chez Amine, ni chez Salma.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestConfiguration.class)
class StatsRepositoryIT {

    private static final long AMINE = 12L;
    private static final long YOUSSEF = 13L;
    private static final long SALMA = 3L;
    private static final long CREME_SOLAIRE = 7L;
    private static final long BASKETS = 8L;
    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 12, 10, 0);

    @Autowired
    StatsRepository statsRepository;
    @Autowired
    ParticipationRepository participationRepository;
    @Autowired
    ClickRepository clickRepository;
    @Autowired
    ConversionRepository conversionRepository;
    @Autowired
    CommissionRepository commissionRepository;
    @Autowired
    CampaignBudgetRepository campaignBudgetRepository;
    @Autowired
    EntityManager em;

    private long amineParticipation;

    @BeforeEach
    void afterScenarios21To52() {
        Participation amine = participationRepository.save(new Participation(CREME_SOLAIRE, AMINE, "aB3dE5gH7j"));
        amineParticipation = amine.getId();

        // 2.1 et 2.2 : 3 clics dont 1 non facturable
        UUID visitorClick = click(amineParticipation, "a", true, T0);
        click(amineParticipation, "a", false, T0.plusMinutes(2));
        click(amineParticipation, "a", true, T0.plusMinutes(15));

        // 4.1, 5.1 et 5.2 : CMD-1001 validée, CMD-1002 refusée
        commissionRepository.save(commission(amineParticipation, visitorClick, "CMD-1001")).validate();
        commissionRepository.save(commission(amineParticipation, visitorClick, "CMD-1002")).refuse("commande annulée");
        campaignBudgetRepository.insertIfAbsent(CREME_SOLAIRE, new BigDecimal("1000.00"));
        em.createNativeQuery("UPDATE affiliate_campaign_budgets SET engaged = 50 WHERE campaign_id = ?")
                .setParameter(1, CREME_SOLAIRE).executeUpdate();

        // Bruit : Youssef sur « Baskets »
        Participation youssef = participationRepository.save(new Participation(BASKETS, YOUSSEF, "zY9xW7vU5t"));
        click(youssef.getId(), "b", true, T0);

        em.flush();
        em.clear();
    }

    // ---------- Scénario 6.1.1 : Amine ----------

    @Test
    void amineSeesThreeClicksTwoConversionsAnd50MadValidated() {
        Page<ParticipationStatsRow> page = statsRepository.participationStats(AMINE, PageRequest.of(0, 20));

        assertThat(page.getTotalElements()).isEqualTo(1); // pas la participation de Youssef
        ParticipationStats stats = page.getContent().get(0).toStats();
        assertThat(stats.participationId()).isEqualTo(amineParticipation);
        assertThat(stats.code()).isEqualTo("aB3dE5gH7j");
        assertThat(stats.clicks()).isEqualTo(3); // pas 6 : pas de produit cartésien
        assertThat(stats.nonBillableClicks()).isEqualTo(1);
        assertThat(stats.conversions()).isEqualTo(2);
        assertThat(stats.commissions().validated()).isEqualByComparingTo("50.00");
        assertThat(stats.commissions().refused()).isEqualByComparingTo("50.00"); // pas 150
        assertThat(stats.commissions().pending()).isEqualByComparingTo("0");
        assertThat(stats.commissions().gains()).isEqualByComparingTo("50.00");
    }

    @Test
    void aParticipationWithoutActivityAppearsWithZeros() {
        participationRepository.save(new Participation(BASKETS, AMINE, "cD4eF6hI8k"));
        em.flush();

        Page<ParticipationStatsRow> page = statsRepository.participationStats(AMINE, PageRequest.of(0, 20));

        ParticipationStats baskets = page.getContent().stream().map(ParticipationStatsRow::toStats)
                .filter(s -> s.campaignId().equals(BASKETS)).findFirst().orElseThrow();
        assertThat(baskets.clicks()).isZero();
        assertThat(baskets.conversions()).isZero();
        assertThat(baskets.commissions().gains()).isEqualByComparingTo("0");
    }

    @Test
    void theParticipationsArePaginated() {
        participationRepository.save(new Participation(BASKETS, AMINE, "cD4eF6hI8k"));
        em.flush();

        Page<ParticipationStatsRow> first = statsRepository.participationStats(AMINE, PageRequest.of(0, 1));

        assertThat(first.getContent()).hasSize(1);
        assertThat(first.getTotalElements()).isEqualTo(2);
        assertThat(first.getTotalPages()).isEqualTo(2);
    }

    // ---------- Scénario 6.1.2 : Salma ----------

    @Test
    void salmaSeesTheSameIndicatorsAnd50MadEngagedOn1000() {
        List<CampaignStatsRow> rows = statsRepository.campaignStats(List.of(CREME_SOLAIRE));

        assertThat(rows).hasSize(1); // pas « Baskets »
        CampaignStats stats = rows.get(0).toStats(new BigDecimal("1000.00"));
        assertThat(stats.campaignId()).isEqualTo(CREME_SOLAIRE);
        assertThat(stats.clicks()).isEqualTo(3);
        assertThat(stats.nonBillableClicks()).isEqualTo(1);
        assertThat(stats.conversions()).isEqualTo(2);
        assertThat(stats.commissions().validated()).isEqualByComparingTo("50.00");
        assertThat(stats.budgetEngaged()).isEqualByComparingTo("50.00");
        assertThat(stats.budgetTotal()).isEqualByComparingTo("1000.00");
    }

    @Test
    void aCampaignWithoutBudgetLineTakesItsTotalFromOffer() {
        List<CampaignStatsRow> rows = statsRepository.campaignStats(List.of(BASKETS));

        CampaignStats baskets = rows.get(0).toStats(new BigDecimal("300.00"));
        assertThat(baskets.clicks()).isEqualTo(1);
        assertThat(baskets.budgetEngaged()).isEqualByComparingTo("0");
        assertThat(baskets.budgetTotal()).isEqualByComparingTo("300.00");
    }

    // ---------- helpers ----------

    private UUID click(long participationId, String ipHashChar, boolean billable, LocalDateTime at) {
        return clickRepository.save(new Click(participationId, ipHashChar.repeat(64), billable, at)).getId();
        // metrics.clic(billable);

    }

    private Commission commission(long participationId, UUID clickId, String orderId) {
        Conversion conversion = conversionRepository.save(
                new Conversion(clickId, SALMA, orderId, ConversionType.SALE, T0.plusMinutes(5)));
        return new Commission(participationId, clickId, conversion.getId(), new BigDecimal("50.00"), T0.plusMinutes(5));
    }

    // ---------- Scénario 6.1.1 : la commission refusée apparaît avec son motif
    // ----------

    @Test
    void amineSeesHisRefusedCommissionWithItsReason() {
        Page<PublisherCommission> page = commissionRepository.commissionsOfPublisher(AMINE, PageRequest.of(0, 20));

        assertThat(page.getTotalElements()).isEqualTo(2); // pas la commission de Youssef
        assertThat(page.getContent())
                .extracting(PublisherCommission::status, PublisherCommission::reason,
                        PublisherCommission::countedInGains)
                .containsExactlyInAnyOrder(
                        tuple(CommissionStatus.VALIDEE, null, true),
                        tuple(CommissionStatus.REFUSEE, "commande annulée", false));
        assertThat(page.getContent()).allMatch(c -> c.campaignId().equals(CREME_SOLAIRE));
    }

    @Test
    void theListAndTheTotalsTellTheSameGains() {
        BigDecimal countedInList = commissionRepository.commissionsOfPublisher(AMINE, PageRequest.of(0, 20))
                .getContent().stream()
                .filter(PublisherCommission::countedInGains)
                .map(PublisherCommission::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal gains = statsRepository.participationStats(AMINE, PageRequest.of(0, 20))
                .getContent().get(0).toStats().commissions().gains();

        assertThat(countedInList).isEqualByComparingTo(gains); // 50.00 des deux côtés
    }

    @Test
    void aPublisherWithoutCommissionGetsAnEmptyPage() {
        Page<PublisherCommission> page = commissionRepository.commissionsOfPublisher(YOUSSEF, PageRequest.of(0, 20));

        assertThat(page.getContent()).isEmpty();
        assertThat(page.getTotalElements()).isZero();
    }
}