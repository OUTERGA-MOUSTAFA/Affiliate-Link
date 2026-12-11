package com.affiliateLink.integration;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.affiliateLink.affiliate.internal.service.support.CommissionRecorder;
import com.affiliateLink.common.ConflictException;
import com.affiliateLink.offer.CampaignInfo;

/** Scénario 4.3 : deux réservations simultanées sur les 50 derniers MAD ; une seule passe. */
class BudgetReservationIT extends AbstractIntegrationTest {

    private static final long CREME_SOLAIRE = 1L;
    private static final CampaignInfo CAMPAIGN = new CampaignInfo(CREME_SOLAIRE, 1L, 1L, "Crème solaire",
            LocalDate.now(), LocalDate.now().plusDays(30), new BigDecimal("1000.00"), "CPC",
            new BigDecimal("50.00"), "ACTIVE", "https://example.com");

    @Autowired CommissionRecorder commissionRecorder;
    @Autowired PlatformTransactionManager transactionManager;

    private long participationId;
    private UUID firstClick;
    private UUID secondClick;

    @BeforeEach
    void onlyFiftyMadRemainOnCremeSolaire() {
        participationId = jdbcTemplate.queryForObject("""
                INSERT INTO affiliate_participations (campaign_id, publisher_id, code)
                VALUES (?, 12, 'aB3dE5gH7j') RETURNING id""", Long.class, CREME_SOLAIRE);
        firstClick = insertClick();
        secondClick = insertClick();
        jdbcTemplate.update("INSERT INTO affiliate_campaign_budgets (campaign_id, total, engaged) VALUES (?, 1000, 950)",
                CREME_SOLAIRE);
    }

    @Test
    void twoSimultaneousReservationsOnTheLast50MadOnlyOneIsAccepted() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = pool.submit(() -> reserve(start, firstClick));
            Future<String> second = pool.submit(() -> reserve(start, secondClick));
            start.countDown();   // les deux partent en même temps

            assertThat(List.of(first.get(10, SECONDS), second.get(10, SECONDS)))
                    .containsExactlyInAnyOrder("ACCEPTEE", "BUDGET_EPUISE");
        } finally {
            pool.shutdownNow();
        }

        assertThat(count("SELECT COUNT(*) FROM affiliate_commissions")).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT engaged FROM affiliate_campaign_budgets WHERE campaign_id = ?", BigDecimal.class, CREME_SOLAIRE))
                .isEqualByComparingTo("1000.00");   // exactement le budget, jamais au-delà
    }

    @Test
    void aReservationAboveWhatRemainsCreatesNothing() {
        jdbcTemplate.update("UPDATE affiliate_campaign_budgets SET engaged = 960 WHERE campaign_id = ?", CREME_SOLAIRE);

        assertThat(reserveNow(firstClick)).isEqualTo("BUDGET_EPUISE");
        assertThat(count("SELECT COUNT(*) FROM affiliate_commissions")).isZero();
    }

    /** Chaque réservation dans sa propre transaction, comme deux requêtes HTTP. */
    private String reserve(CountDownLatch start, UUID clickId) throws InterruptedException {
        start.await();
        return reserveNow(clickId);
    }

    private String reserveNow(UUID clickId) {
        try {
            new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                    commissionRecorder.create(CAMPAIGN, participationId, clickId, null));
            return "ACCEPTEE";
        } catch (ConflictException e) {
            return "BUDGET_EPUISE";
        }
    }

    private UUID insertClick() {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO affiliate_clicks (id, participation_id, ip_hash, billable) VALUES (?, ?, ?, true)",
                id, participationId, "a".repeat(64));
        return id;
    }
}