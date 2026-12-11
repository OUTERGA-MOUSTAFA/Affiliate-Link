package com.affiliateLink.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import static java.util.concurrent.TimeUnit.SECONDS;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.affiliateLink.common.BudgetEpuise;

/**
 * Commissions créées par le postback (CPA) et par le clic (CPC), avec le budget
 * de la campagne.
 */
@RecordApplicationEvents
class CommissionJourneyIT extends AbstractIntegrationTest {

    @Autowired
    ApplicationEvents events;
    // ---------- Scénario 4.1 : la commission d'une vente (CPA) ----------

    @Test
    void salmasSaleCreatesA50MadCommissionAndOnlyOneWhenSentAgain() throws Exception {
        long salma = activeAdvertiser("Salma Cosmetics");
        long cremeSolaire = activeCampaign(salma, "Crème solaire", "CPA_FIXED", "50.00");
        UUID click = clickOn(joinAndGetCode(cremeSolaire, activePublisher()));

        declare(salma, click, "CMD-1001").andExpect(status().isCreated());
        declare(salma, click, "CMD-1001").andExpect(status().isOk());

        assertThat(count("SELECT COUNT(*) FROM affiliate_commissions WHERE status = 'EN_ATTENTE'")).isEqualTo(1);
        assertThat(remaining(cremeSolaire)).isEqualByComparingTo("950.00");
        assertThat(events.stream(BudgetEpuise.class)).isEmpty();
    }

    // ---------- Scénario 4.2 : une campagne au clic jusqu'à l'épuisement du budget
    // (CPC) ----------

    @Test
    void aCpcCampaignPaysBillableClicksAndStillRedirectsWhenTheBudgetRunsOut() throws Exception {
        long salma = activeAdvertiser("Salma Cosmetics");
        long serumEclat = activeCampaign(salma, "Sérum éclat", "CPC", "400.00");
        String amineLink = joinAndGetCode(serumEclat, activePublisher());

        visit(amineLink, "196.200.10.1").andExpect(status().isFound()); // 400 → restant 600
        visit(amineLink, "196.200.10.1").andExpect(status().isFound()); // même visiteur : non facturable
        visit(amineLink, "41.250.3.7").andExpect(status().isFound()); // 400 → restant 200
        visit(amineLink, "105.66.1.9").andExpect(status().isFound()); // 200 < 400 : pas de commission, mais 302

        assertThat(count("SELECT COUNT(*) FROM affiliate_clicks")).isEqualTo(4); // tous enregistrés
        assertThat(count("SELECT COUNT(*) FROM affiliate_commissions")).isEqualTo(2);
        assertThat(remaining(serumEclat)).isEqualByComparingTo("200.00");
        // 4.2.4 : (automatique) le budget est épuisé, un seul BudgetEpuise est publié
        assertThat(events.stream(BudgetEpuise.class)).containsExactly(new BudgetEpuise(serumEclat));
    }

    // ---------- helpers ----------

    private org.springframework.test.web.servlet.ResultActions declare(long advertiser, UUID clickId, String orderId)
            throws Exception {
        return anonymousMvc.perform(post("/api/postbacks").with(asAdvertiser(advertiser))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"clickId":"%s","orderId":"%s","type":"SALE"}""".formatted(clickId, orderId)));
    }

    private org.springframework.test.web.servlet.ResultActions visit(String code, String ip) throws Exception {
        return anonymousMvc.perform(get("/r/{code}", code).with(request -> {
            request.setRemoteAddr(ip);
            return request;
        }));
    }

    private BigDecimal remaining(long campaignId) {
        return jdbcTemplate.queryForObject(
                "SELECT total - engaged FROM affiliate_campaign_budgets WHERE campaign_id = ?",
                BigDecimal.class, campaignId);
    }

        /** Une déclaration qui attend le signal de départ, puis renvoie le statut HTTP. */
        //Callable submit à deux version: Runnable o Callable
    private Callable<Integer> declareWhenReleased(CountDownLatch start, long advertiser, UUID clickId,
            String orderId) {
        return () -> {
            start.await();
            return declare(advertiser, clickId, orderId).andReturn().getResponse().getStatus();// katleh lina exception
        };
    }

    private BigDecimal totalCommissions(long campaignId) {
        return jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(c.amount), 0) FROM affiliate_commissions c
                JOIN affiliate_participations p ON p.id = c.participation_id
                WHERE p.campaign_id = ?""", BigDecimal.class, campaignId);
    }


        // ---------- Scénario 4.3 : deux déclarations simultanées sur la fin du budget ----------

    @Test
    void twoSimultaneousSalesOnTheLast50MadOneIs201TheOther409() throws Exception {
        long salma = activeAdvertiser("Salma Cosmetics");
        long cremeSolaire = activeCampaign(salma, "Crème solaire", "CPA_FIXED", "50.00");
        String amineLink = joinAndGetCode(cremeSolaire, activePublisher());
        for (int i = 1; i <= 19; i++) {   // 19 × 50 = 950 engagés : il reste 50 MAD, une seule commission
            declare(salma, clickOn(amineLink), "CMD-" + (1000 + i)).andExpect(status().isCreated());
        }
        UUID firstVisitor = clickOn(amineLink);
        UUID secondVisitor = clickOn(amineLink);

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> cmd2001 = pool.submit(declareWhenReleased(start, salma, firstVisitor, "CMD-2001"));
            Future<Integer> cmd2002 = pool.submit(declareWhenReleased(start, salma, secondVisitor, "CMD-2002"));
            start.countDown();   // les deux partent en même temps

            assertThat(List.of(cmd2001.get(10, SECONDS), cmd2002.get(10, SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        } finally {
            pool.shutdownNow();
        }

        assertThat(totalCommissions(cremeSolaire)).isEqualByComparingTo("1000.00");   // jamais au-delà
        assertThat(remaining(cremeSolaire)).isEqualByComparingTo("0.00");
        // la déclaration refusée est annulée en entier, conversion comprise
        assertThat(count("SELECT COUNT(*) FROM affiliate_conversions WHERE order_id IN ('CMD-2001', 'CMD-2002')"))
                .isEqualTo(1);
    }
}