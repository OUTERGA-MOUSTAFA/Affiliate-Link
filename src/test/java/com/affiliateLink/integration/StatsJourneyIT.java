package com.affiliateLink.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.jayway.jsonpath.JsonPath;

/**
 * Feature 6 · Tableaux de bord : scénario 6.1, de la requête HTTP au JSON.
 * Départ (scénarios 2.1, 2.2, 4.1, 5.1, 5.2) : 3 clics dont 1 non facturable, ventes CMD-1001 (validée)
 * et CMD-1002 (refusée, « commande annulée ») sur « Crème solaire » (CPA 50 MAD, budget 1 000 MAD).
 */
class StatsJourneyIT extends AbstractIntegrationTest {

    private long salma;
    private long amine;
    private long cremeSolaire;

    @BeforeEach
    void afterScenarios21To52() throws Exception {
        salma = activeAdvertiser("Salma Cosmetics");
        amine = activePublisher();
        cremeSolaire = activeCampaign(salma, "Crème solaire", "CPA_FIXED", "50.00");
        String amineLink = joinAndGetCode(cremeSolaire, amine);

        UUID firstVisitor = clickFrom(amineLink, "196.200.10.1");    // 2.1 : facturable
        clickFrom(amineLink, "196.200.10.1");                         // 2.2 : même visiteur, non facturable
        UUID secondVisitor = clickFrom(amineLink, "41.250.3.7");     // facturable

        long cmd1001 = declare(firstVisitor, "CMD-1001");            // 4.1
        long cmd1002 = declare(secondVisitor, "CMD-1002");           // 5.2.1
        anonymousMvc.perform(patch("/api/commissions/{id}/validate", cmd1001).with(asAdvertiser(salma)))
                .andExpect(status().isOk());                          // 5.1
        anonymousMvc.perform(patch("/api/commissions/{id}/refuse", cmd1002).with(asAdvertiser(salma))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"reason":"commande annulée"}"""))
                .andExpect(status().isOk());                          // 5.2.4
    }

    @Test
    void amineSeesHisPerformances() throws Exception {                // 6.1.1
        anonymousMvc.perform(get("/api/publishers/me/stats").with(asPublisher(amine)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].clicks").value(3))
                .andExpect(jsonPath("$.content[0].nonBillableClicks").value(1))
                .andExpect(jsonPath("$.content[0].billableClicks").value(2))
                .andExpect(jsonPath("$.content[0].conversions").value(2))
                .andExpect(jsonPath("$.content[0].commissions.validated").value(50.0))
                .andExpect(jsonPath("$.content[0].commissions.refused").value(50.0))
                .andExpect(jsonPath("$.content[0].commissions.gains").value(50.0));   // la refusée n'est pas comptée
    }

    @Test
    void amineSeesHisRefusedCommissionWithItsReason() throws Exception {   // 6.1.1
        anonymousMvc.perform(get("/api/publishers/me/commissions").with(asPublisher(amine)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[?(@.status == 'REFUSEE')].reason").value("commande annulée"))
                .andExpect(jsonPath("$.content[?(@.status == 'REFUSEE')].countedInGains").value(false));
    }

    @Test
    void salmaSeesTheIndicatorsOfHerCampaign() throws Exception {     // 6.1.2
        anonymousMvc.perform(get("/api/advertisers/me/campaigns/stats").with(asAdvertiser(salma)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].campaignId").value(cremeSolaire))
                .andExpect(jsonPath("$.content[0].clicks").value(3))
                .andExpect(jsonPath("$.content[0].nonBillableClicks").value(1))
                .andExpect(jsonPath("$.content[0].conversions").value(2))
                .andExpect(jsonPath("$.content[0].budgetEngaged").value(50.0))
                .andExpect(jsonPath("$.content[0].budgetTotal").value(1000.0))
                .andExpect(jsonPath("$.content[0].budgetRemaining").value(950.0));
    }

    @Test
    void salmaSeesTheDetailOfHerCampaign() throws Exception {
        anonymousMvc.perform(get("/api/advertisers/me/campaigns/{id}/stats", cremeSolaire).with(asAdvertiser(salma)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clicks").value(3))
                .andExpect(jsonPath("$.budgetRemaining").value(950.0));
    }

    // ---------- helpers ----------

    /** Un visiteur ouvre le lien depuis cette IP ; renvoie l'aff_click_id de la redirection. */
    private UUID clickFrom(String code, String ip) throws Exception {
        String location = anonymousMvc.perform(get("/api/r/{code}", code).with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                }))
                .andExpect(status().isFound())
                .andReturn().getResponse().getHeader("Location");
        return UUID.fromString(location.substring(location.indexOf("aff_click_id=") + "aff_click_id=".length()));
    }

    /** Salma déclare la vente ; renvoie l'id de la commission créée. */
    private long declare(UUID clickId, String orderId) throws Exception {
        String json = anonymousMvc.perform(post("/api/postbacks").with(asAdvertiser(salma))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clickId":"%s","orderId":"%s","type":"SALE"}""".formatted(clickId, orderId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long conversionId = ((Number) JsonPath.read(json, "$.id")).longValue();
        return jdbcTemplate.queryForObject("SELECT id FROM affiliate_commissions WHERE conversion_id = ?",
                Long.class, conversionId);
    }
}