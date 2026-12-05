package com.affiliateLink.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Un publisher connecté lit les offres, mais ne peut ni écrire (403) ni utiliser les routes admin (403). */
class PublisherAccessIT extends AbstractIntegrationTest {

    private long advertiserId;
    private long offerId;
    private long campaignId;
    private long publisherId;
    private String token;

    @BeforeEach
    void aPublisherAndAnExistingOffer() throws Exception {
        advertiserId = activeAdvertiser("Acme");
        offerId = createOffer(advertiserId, "Pro VPN", "TECH");
        campaignId = createCampaign(offerId, "Lancement");

        String email = uniqueEmail();
        publisherId = createPublisher(email);
        setProfileStatus(publisherId, "ACTIVE");
        token = accessTokenOf(email);
    }

    /** Requête envoyée en tant que publisher (vrai JWT). */
    private MockHttpServletRequestBuilder asPublisher(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + token);
    }

    // Bodies VALIDES : sinon @Valid renvoie 400 avant que @PreAuthorize ne réponde 403
    private String offerBody() {
        return """
                {"advertiserId":%d,"title":"Hack","description":"d","landingUrl":"https://example.com","niche":"TECH","tags":[]}
                """.formatted(advertiserId);
    }

    private String campaignBody() {
        return """
                {"name":"Hack","startDate":"%s","endDate":"%s","budget":1000.00,"payoutModel":"CPC","payoutValue":0.50}
                """.formatted(LocalDate.now(), LocalDate.now().plusDays(30));
    }

    // ---------- lecture autorisée ----------

    @Test
    void aPublisherCanReadOffersAndCampaigns() throws Exception {
        anonymousMvc.perform(asPublisher(get("/api/offres"))).andExpect(status().isOk());
        anonymousMvc.perform(asPublisher(get("/api/offres/{id}", offerId))).andExpect(status().isOk());
        anonymousMvc.perform(asPublisher(get("/api/campaigns"))).andExpect(status().isOk());
    }

    // ---------- écritures refusées ----------

    @Test
    void aPublisherCannotCreateAnOffer() throws Exception {
        anonymousMvc.perform(asPublisher(post("/api/offres"))
                        .contentType(MediaType.APPLICATION_JSON).content(offerBody()))
                .andExpect(status().isForbidden());
        // rien n'a été écrit
        org.assertj.core.api.Assertions.assertThat(count("SELECT COUNT(*) FROM offer_offers WHERE title = 'Hack'")).isZero();
    }

    @Test
    void aPublisherCannotUpdateAnOffer() throws Exception {
        anonymousMvc.perform(asPublisher(put("/api/offres/{id}", offerId))
                        .contentType(MediaType.APPLICATION_JSON).content(offerBody()))
                .andExpect(status().isForbidden());
    }

    @Test
    void aPublisherCannotCreateACampaign() throws Exception {
        anonymousMvc.perform(asPublisher(post("/api/offres/{id}/campaigns", offerId))
                        .contentType(MediaType.APPLICATION_JSON).content(campaignBody()))
                .andExpect(status().isForbidden());
    }

    @Test
    void aPublisherCannotChangeACampaignStatus() throws Exception {
        anonymousMvc.perform(asPublisher(patch("/api/campaigns/{id}/status", campaignId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PAUSED\"}"))
                .andExpect(status().isForbidden());
    }

    // ---------- routes admin refusées ----------

    @Test
    void aPublisherCannotUseAdminRoutes() throws Exception {
        anonymousMvc.perform(asPublisher(patch("/api/admin/profiles/{id}/status", publisherId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isForbidden());
        anonymousMvc.perform(asPublisher(get("/api/advertisers"))).andExpect(status().isForbidden());
        anonymousMvc.perform(asPublisher(get("/api/publishers"))).andExpect(status().isForbidden());
    }
}