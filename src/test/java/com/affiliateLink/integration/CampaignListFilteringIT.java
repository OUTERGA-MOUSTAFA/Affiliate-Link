package com.affiliateLink.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
// import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * GET /api/campaigns : un advertiser ne voit que ses campagnes ; admin et
 * publisher voient tout.
 */
class CampaignListFilteringIT extends AbstractIntegrationTest {

    private long acme;
    private long acmeCampaign;

    @BeforeEach
    void twoAdvertisersWithOneCampaignEach() throws Exception {
        acme = activeAdvertiser("Acme");
        long rival = activeAdvertiser("Rival");
        acmeCampaign = createCampaign(createOffer(acme, "Acme VPN", "TECH"), "Acme launch");
        createCampaign(createOffer(rival, "Rival VPN", "TECH"), "Rival launch");
    }

    @Test
    void anAdvertiserSeesOnlyHisCampaigns() throws Exception {
        anonymousMvc.perform(get("/api/campaigns").with(asAdvertiser(acme)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(acmeCampaign));
    }

    @Test
    void theStatusFilterStillAppliesToTheAdvertisersOwnCampaigns() throws Exception {
        anonymousMvc.perform(get("/api/campaigns").param("status", "DRAFT").with(asAdvertiser(acme)))
                .andExpect(jsonPath("$.length()").value(1));
        anonymousMvc.perform(get("/api/campaigns").param("status", "ACTIVE").with(asAdvertiser(acme)))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void theAdminSeesEveryCampaign() throws Exception {
        mockMvc.perform(get("/api/campaigns")).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void aPublisherSeesEveryCampaign() throws Exception {
        anonymousMvc.perform(get("/api/campaigns").with(asPublisher(activePublisher())))
                .andExpect(jsonPath("$.length()").value(2));
    }

}