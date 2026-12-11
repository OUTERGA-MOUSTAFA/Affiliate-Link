package com.affiliateLink.integration;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.affiliateLink.affiliate.internal.service.CommissionReviewService;
import com.affiliateLink.common.InvalidStatusTransitionException;

/** Scénario 5.2.4 : un refus rend le montant une seule fois, même cliqué deux fois en même temps. */
class CommissionRefusalIT extends AbstractIntegrationTest {

    private static final long CREME_SOLAIRE = 1L;

    @Autowired CommissionReviewService commissionReviewService;

    private long cmd1002;

    @BeforeEach
    void twoPendingCommissionsOf50MadOnCremeSolaire() {
        long participationId = jdbcTemplate.queryForObject("""
                INSERT INTO affiliate_participations (campaign_id, publisher_id, code)
                VALUES (?, 12, 'aB3dE5gH7j') RETURNING id""", Long.class, CREME_SOLAIRE);
        UUID clickId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO affiliate_clicks (id, participation_id, ip_hash, billable) VALUES (?, ?, ?, true)",
                clickId, participationId, "a".repeat(64));
        jdbcTemplate.update("INSERT INTO affiliate_campaign_budgets (campaign_id, total, engaged) VALUES (?, 1000, 100)",
                CREME_SOLAIRE);
        insertPendingCommission(participationId, clickId);                 // CMD-1001
        cmd1002 = insertPendingCommission(participationId, clickId);       // CMD-1002
    }

    @Test
    void salmaRefusesCmd1002AndThe50MadAreGivenBack() {
        commissionReviewService.refuse(cmd1002, "commande annulée");

        assertThat(remaining()).isEqualByComparingTo("950.00");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM affiliate_commissions WHERE id = ?", String.class, cmd1002)).isEqualTo("REFUSEE");
    }

    @Test
    void twoSimultaneousRefusalsReleaseTheAmountOnlyOnce() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = pool.submit(() -> refuse(start));
            Future<String> second = pool.submit(() -> refuse(start));
            start.countDown();

            assertThat(List.of(first.get(10, SECONDS), second.get(10, SECONDS)))
                    .containsExactlyInAnyOrder("REFUSEE", "DEJA_REFUSEE");
        } finally {
            pool.shutdownNow();
        }

        assertThat(remaining()).isEqualByComparingTo("950.00");   // pas 1000
    }

    private String refuse(CountDownLatch start) throws InterruptedException {
        start.await();
        try {
            commissionReviewService.refuse(cmd1002, "commande annulée");   // @Transactional : sa propre transaction
            return "REFUSEE";
        } catch (InvalidStatusTransitionException e) {
            return "DEJA_REFUSEE";
        }
    }

    private long insertPendingCommission(long participationId, UUID clickId) {
        long conversionId = jdbcTemplate.queryForObject("""
                INSERT INTO affiliate_conversions (click_id, advertiser_id, order_id, type)
                VALUES (?, 3, ?, 'SALE') RETURNING id""", Long.class, clickId, "CMD-" + UUID.randomUUID());
        return jdbcTemplate.queryForObject("""
                INSERT INTO affiliate_commissions (participation_id, click_id, conversion_id, amount)
                VALUES (?, ?, ?, 50.00) RETURNING id""", Long.class, participationId, clickId, conversionId);
    }

    private BigDecimal remaining() {
        return jdbcTemplate.queryForObject(
                "SELECT total - engaged FROM affiliate_campaign_budgets WHERE campaign_id = ?",
                BigDecimal.class, CREME_SOLAIRE);
    }
}