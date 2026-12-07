package com.affiliateLink.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import static com.affiliateLink.ProblemDetailMatchers.noInternalDetails;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Un advertiser connecté lit et écrit les offres/campagnes, mais n'accède pas
 * aux routes admin (403).
 */
class AdvertiserAccessIT extends AbstractIntegrationTest {

    private long advertiserId;
    private long offerId;
    private long campaignId;
    private String token;

    @BeforeEach
    void anActiveAdvertiserWithAnOffer() throws Exception {
        String email = uniqueEmail();
        advertiserId = createAdvertiser(email, "Acme");
        setProfileStatus(advertiserId, "ACTIVE");
        token = accessTokenOf(email);
        offerId = createOffer(advertiserId, "Pro VPN", "TECH");
        campaignId = createCampaign(offerId, "Lancement");
    }

    private MockHttpServletRequestBuilder asAdvertiser(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + token);
    }

    private String offerBody() {
        return """
                {"title":"Nouvelle offre","description":"d","landingUrl":"https://example.com","niche":"TECH","tags":[]}
                """.formatted(advertiserId);
    }

    @Test
    void anAdvertiserCanReadOffersAndCampaigns() throws Exception {
        anonymousMvc.perform(asAdvertiser(get("/api/offres"))).andExpect(status().isOk());
        anonymousMvc.perform(asAdvertiser(get("/api/campaigns"))).andExpect(status().isOk());
    }

    @Test
    void anAdvertiserCanCreateAndUpdateAnOffer() throws Exception {
        anonymousMvc.perform(asAdvertiser(post("/api/offres"))
                .contentType(MediaType.APPLICATION_JSON).content(offerBody()))
                .andExpect(status().isCreated());
        anonymousMvc.perform(asAdvertiser(put("/api/offres/{id}", offerId))
                .contentType(MediaType.APPLICATION_JSON).content(offerBody()))
                .andExpect(status().isOk());
    }

    @Test
    void anAdvertiserCanManageCampaigns() throws Exception {
        anonymousMvc.perform(asAdvertiser(post("/api/offres/{id}/campaigns", offerId))
                .contentType(MediaType.APPLICATION_JSON).content(
                        """
                                {"name":"Été","startDate":"%s","endDate":"%s","budget":1000.00,"payoutModel":"CPC","payoutValue":0.50}
                                """
                                .formatted(LocalDate.now(), LocalDate.now().plusDays(30))))
                .andExpect(status().isCreated());
        anonymousMvc.perform(asAdvertiser(patch("/api/campaigns/{id}/status", campaignId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void anAdvertiserCannotUseAdminRoutes() throws Exception {
        anonymousMvc.perform(asAdvertiser(patch("/api/admin/profiles/{id}/status", advertiserId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isForbidden());
        assertThat(count("SELECT COUNT(*) FROM profile_profiles WHERE status = 'ACTIVE' AND id = " + advertiserId))
                .isEqualTo(1);
        anonymousMvc.perform(asAdvertiser(get("/api/advertisers"))).andExpect(status().isForbidden());
        anonymousMvc.perform(asAdvertiser(get("/api/publishers"))).andExpect(status().isForbidden());
    }

    @Test
    void anAdminCannotCreateAnOffer() throws Exception {
        mockMvc.perform(post("/api/offres").contentType(MediaType.APPLICATION_JSON).content(offerBody()))
                .andExpect(status().isForbidden());
    }

    @Test
    void aForbiddenWriteIsReturnedAsProblemDetail() throws Exception {
        mockMvc.perform(post("/api/offres").contentType(MediaType.APPLICATION_JSON).content(offerBody()))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("Accès refusé"))
                .andExpect(noInternalDetails("hasRole", "PreAuthorize"));
    }

    @Test
    void anAdminCannotCreateACampaign() throws Exception {
        mockMvc.perform(post("/api/offres/{id}/campaigns", offerId)
                .contentType(MediaType.APPLICATION_JSON).content(
                        """
                                {"name":"Admin","startDate":"%s","endDate":"%s","budget":1000.00,"payoutModel":"CPC","payoutValue":0.50}
                                """
                                .formatted(LocalDate.now(), LocalDate.now().plusDays(30))))
                .andExpect(status().isForbidden());
    }

    @Test
    void anAdminCanChangeACampaignStatus() throws Exception {
        // modération : l'admin peut activer/mettre en pause une campagne
        mockMvc.perform(patch("/api/campaigns/{id}/status", campaignId)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void anAdvertiserIdSentInTheBodyIsIgnoredTheOfferBelongsToTheTokenOwner() throws Exception {
        long victim = activeAdvertiser("Victim");

        String json = anonymousMvc.perform(asAdvertiser(post("/api/offres"))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"advertiserId":%d,"title":"Usurpation","description":"d",
                         "landingUrl":"https://example.com","niche":"TECH","tags":[]}
                        """.formatted(victim)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<Integer>read(json, "$.advertiserId").longValue()).isEqualTo(advertiserId);
        assertThat(count("SELECT COUNT(*) FROM offer_offers WHERE advertiser_id = " + victim)).isZero();
    }
}