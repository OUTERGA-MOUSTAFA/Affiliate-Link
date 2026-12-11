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
}