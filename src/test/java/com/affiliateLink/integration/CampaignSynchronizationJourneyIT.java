package com.affiliateLink.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Feature 8 · Synchronisation entre modules : scénarios 8.1 et 8.2 de bout en bout.
 * Les listeners sont asynchrones : on attend avec Awaitility un état lu en base (jamais en rejouant /api/r/{code},
 * qui enregistrerait des clics), puis on vérifie le lien une seule fois.
 */
class CampaignSynchronizationJourneyIT extends AbstractIntegrationTest {

    private static final Duration WAIT = Duration.ofSeconds(10);

    // ---------- Scénario 8.1 : la fin d'une campagne au clic ----------

    @Test
    void scenario81_anExhaustedBudgetPausesSerumEclatAndAminesLinkStopsRedirecting() throws Exception {
        // Given : scénario 4.2, « Sérum éclat » (1 000 MAD, 400 MAD par clic facturable)
        long salma = activeAdvertiser("Salma Cosmetics");
        long serumEclat = activeCampaign(salma, "Sérum éclat", "CPC", "400.00");
        long amine = activePublisher();
        String amineLink = joinAndGetCode(serumEclat, amine);
        visit(amineLink, "196.200.10.1").andExpect(status().isFound());   // restant 600
        visit(amineLink, "41.250.3.7").andExpect(status().isFound());     // restant 200 < 400 : BudgetEpuise

        // 8.1.1 (automatique) : offer met en pause, affiliate désactive les participations
        awaitAllPublicationsCompleted(2);   // BudgetEpuise (offer) + CampagneMiseEnPause (affiliate)
        assertThat(campaignStatus(serumEclat)).isEqualTo("PAUSED");
        assertThat(activeParticipationsOf(serumEclat)).isZero();

        // 8.1.2 : un troisième visiteur → 404, ni clic ni commission
        long clicksBefore = count("SELECT COUNT(*) FROM affiliate_clicks");
        visit(amineLink, "105.66.1.9").andExpect(status().isNotFound());

        assertThat(count("SELECT COUNT(*) FROM affiliate_clicks")).isEqualTo(clicksBefore);
        assertThat(count("SELECT COUNT(*) FROM affiliate_commissions")).isEqualTo(2);
        // les deux commissions déjà gagnées restent visibles pour Amine
        anonymousMvc.perform(get("/api/publishers/me/commissions").with(asPublisher(amine)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    // ---------- Scénario 8.2 : la suspension d'une marque ----------

    @Test
    void scenario82_suspendingSalmaPausesHerCampaignsKillsTheLinksAndKeepsAminesCommissions() throws Exception {
        // Given : Salma a deux campagnes actives, North une ; Amine participe aux trois
        long salma = activeAdvertiser("Salma Cosmetics");
        long cremeSolaire = activeCampaign(salma, "Crème solaire", "CPA_FIXED", "50.00");
        long serumEclat = activeCampaign(salma, "Sérum éclat", "CPC", "2.00");
        long cremeNuit = activeCampaign(activeAdvertiser("North"), "Crème nuit");
        long amine = activePublisher();
        String cremeSolaireLink = joinAndGetCode(cremeSolaire, amine);
        joinAndGetCode(serumEclat, amine);
        joinAndGetCode(cremeNuit, amine);
        // une vente passée sur « Crème solaire » : commission de 50 MAD en attente
        declare(salma, clickOn(cremeSolaireLink), "CMD-1001").andExpect(status().isCreated());

        // 8.2.1 : Kenza suspend le compte de Salma
        setProfileStatus(salma, "SUSPENDED");

        // ProfileSuspended → 2 listeners (campagnes, notification) ; puis 1 CampagneMiseEnPause par campagne
        awaitAllPublicationsCompleted(4);
        assertThat(campaignStatus(cremeSolaire)).isEqualTo("PAUSED");
        assertThat(campaignStatus(serumEclat)).isEqualTo("PAUSED");
        assertThat(activeParticipationsOf(cremeSolaire)).isZero();
        assertThat(activeParticipationsOf(serumEclat)).isZero();
        // la campagne d'un autre advertiser n'est pas touchée
        assertThat(campaignStatus(cremeNuit)).isEqualTo("ACTIVE");
        assertThat(activeParticipationsOf(cremeNuit)).isEqualTo(1);

        // 8.2.2 : un visiteur ouvre le lien d'Amine sur « Crème solaire » → 404
        anonymousMvc.perform(get("/api/r/{code}", cremeSolaireLink)).andExpect(status().isNotFound());

        // 8.2.3 : Amine consulte ses performances, ses commissions passées restent visibles
        anonymousMvc.perform(get("/api/publishers/me/commissions").with(asPublisher(amine)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].campaignId").value((int) cremeSolaire))
                .andExpect(jsonPath("$.content[0].amount").value(50.0))
                .andExpect(jsonPath("$.content[0].status").value("EN_ATTENTE"));
        anonymousMvc.perform(get("/api/publishers/me/stats").with(asPublisher(amine)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));   // participations inactives toujours listées
    }

    // ---------- helpers ----------

    /** La chaîne asynchrone est terminée : toutes les publications attendues complétées, aucune en suspens. */
    private void awaitAllPublicationsCompleted(long expected) {
        await().atMost(WAIT).untilAsserted(() -> {
            assertThat(count("SELECT COUNT(*) FROM event_publication WHERE completion_date IS NOT NULL"))
                    .isEqualTo(expected);
            assertThat(count("SELECT COUNT(*) FROM event_publication WHERE completion_date IS NULL"))
                    .isZero();
        });
    }

    private String campaignStatus(long campaignId) {
        return jdbcTemplate.queryForObject("SELECT status FROM offer_campaigns WHERE id = ?", String.class,
                campaignId);
    }

    private long activeParticipationsOf(long campaignId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM affiliate_participations WHERE campaign_id = ? AND active",
                Long.class, campaignId);
    }

    private ResultActions visit(String code, String ip) throws Exception {
        return anonymousMvc.perform(get("/api/r/{code}", code).with(request -> {
            request.setRemoteAddr(ip);
            return request;
        }));
    }

    private ResultActions declare(long advertiser, UUID clickId, String orderId) throws Exception {
        return anonymousMvc.perform(post("/api/postbacks").with(asAdvertiser(advertiser))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"clickId":"%s","orderId":"%s","type":"SALE"}""".formatted(clickId, orderId)));
    }
}