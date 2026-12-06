package com.affiliateLink.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static com.affiliateLink.ProblemDetailMatchers.detail;
import static com.affiliateLink.ProblemDetailMatchers.problem;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

/** Propriété : un advertiser ne modifie que ses offres et campagnes ; l'admin modère. */
class OfferOwnershipIT extends AbstractIntegrationTest {

    private static final String UPDATE = """
            {"title":"Modifiée","description":"d","landingUrl":"https://example.com","niche":"TECH","tags":[]}""";

    private long owner;
    private long intruder;
    private long offerId;
    private long campaignId;

    @BeforeEach
    void anOfferAndACampaignOfTheOwner() throws Exception {
        owner = activeAdvertiser("Owner");
        intruder = activeAdvertiser("Intruder");
        offerId = createOffer(owner, "Pro VPN", "TECH");
        campaignId = createCampaign(offerId, "Lancement");
    }

    private String titleInDatabase() {
        return jdbcTemplate.queryForObject("SELECT title FROM offer_offers WHERE id = ?", String.class, offerId);
    }

    // ---------- l'intrus est refusé et rien ne change ----------

    @Test
    void anotherAdvertiserCannotUpdateTheOffer() throws Exception {
        anonymousMvc.perform(put("/api/offres/{id}", offerId).with(asAdvertiser(intruder))
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATE))
                .andExpect(problem(HttpStatus.FORBIDDEN))
                .andExpect(detail("Accès refusé"));

        assertThat(titleInDatabase()).isEqualTo("Pro VPN");
    }

    @Test
    void anotherAdvertiserCannotAddACampaignToTheOffer() throws Exception {
        anonymousMvc.perform(post("/api/offres/{id}/campaigns", offerId).with(asAdvertiser(intruder))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":"Pirate","startDate":"%s","endDate":"%s","budget":1000.00,"payoutModel":"CPC","payoutValue":0.50}
                                """.formatted(LocalDate.now(), LocalDate.now().plusDays(30))))
                .andExpect(status().isForbidden());

        assertThat(count("SELECT COUNT(*) FROM offer_campaigns WHERE offer_id = " + offerId)).isEqualTo(1);
    }

    @Test
    void anotherAdvertiserCannotChangeTheCampaignStatus() throws Exception {
        anonymousMvc.perform(patch("/api/campaigns/{id}/status", campaignId).with(asAdvertiser(intruder))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isForbidden());

        assertThat(count("SELECT COUNT(*) FROM offer_campaigns WHERE status = 'DRAFT' AND id = " + campaignId))
                .isEqualTo(1);
    }

    // ---------- le propriétaire et l'admin passent ----------

    @Test
    void theOwnerCanUpdateHisOffer() throws Exception {
        anonymousMvc.perform(put("/api/offres/{id}", offerId).with(asAdvertiser(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATE))
                .andExpect(status().isOk());

        assertThat(titleInDatabase()).isEqualTo("Modifiée");
    }

    @Test
    void theAdminCanModerateAnOffer() throws Exception {
        mockMvc.perform(put("/api/offres/{id}", offerId)          // mockMvc = ADMIN
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATE))
                .andExpect(status().isOk());
    }


        private static final String CAMPAIGN = """
            {"name":"Été","startDate":"%s","endDate":"%s","budget":1000.00,"payoutModel":"CPC","payoutValue":0.50}
            """.formatted(LocalDate.now(), LocalDate.now().plusDays(30));

    // ---------- propriétaire autorisé (campagnes) ----------

    @Test
    void theOwnerCanAddACampaignAndChangeItsStatus() throws Exception {
        anonymousMvc.perform(post("/api/offres/{id}/campaigns", offerId).with(asAdvertiser(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(CAMPAIGN))
                .andExpect(status().isCreated());
        anonymousMvc.perform(patch("/api/campaigns/{id}/status", campaignId).with(asAdvertiser(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isNoContent());
    }

    // ---------- ressource inexistante : 404 (pas 403) ----------

    @Test
    void anUnknownOfferReturns404() throws Exception {
        anonymousMvc.perform(put("/api/offres/{id}", 999_999).with(asAdvertiser(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATE))
                .andExpect(status().isNotFound());
        anonymousMvc.perform(post("/api/offres/{id}/campaigns", 999_999).with(asAdvertiser(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(CAMPAIGN))
                .andExpect(status().isNotFound());
    }

    @Test
    void anUnknownCampaignReturns404() throws Exception {
        anonymousMvc.perform(patch("/api/campaigns/{id}/status", 999_999).with(asAdvertiser(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isNotFound());
    }
}