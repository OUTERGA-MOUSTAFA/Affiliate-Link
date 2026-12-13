package com.affiliateLink.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import org.junit.jupiter.api.Test;

class StatsAccessIT extends AbstractIntegrationTest {

    @Test
    void amineCannotSeeTheStatsOfSalmasCampaign() throws Exception {          // 6.1.3
        long salma = activeAdvertiser("Salma Cosmetics");
        long cremeSolaire = activeCampaign(salma, "Crème solaire", "CPA_FIXED", "50.00");

        anonymousMvc.perform(get("/api/advertisers/me/campaigns/{id}/stats", cremeSolaire)
                        .with(asPublisher(activePublisher())))
                .andExpect(status().isForbidden());
    }

    @Test
    void karimCannotSeeTheStatsOfSalmasCampaign() throws Exception {
        long salma = activeAdvertiser("Salma Cosmetics");
        long karim = activeAdvertiser("Karim Sport");
        long cremeSolaire = activeCampaign(salma, "Crème solaire", "CPA_FIXED", "50.00");

        anonymousMvc.perform(get("/api/advertisers/me/campaigns/{id}/stats", cremeSolaire).with(asAdvertiser(karim)))
                .andExpect(status().isForbidden());
    }

    @Test
    void anUnknownCampaignIs404() throws Exception {
        anonymousMvc.perform(get("/api/advertisers/me/campaigns/{id}/stats", 999_999L)
                        .with(asAdvertiser(activeAdvertiser("Salma Cosmetics"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void anAdvertiserCannotReadThePublisherDashboard() throws Exception {
        anonymousMvc.perform(get("/api/publishers/me/stats").with(asAdvertiser(activeAdvertiser("Salma Cosmetics"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void withoutTokenIs401() throws Exception {
        anonymousMvc.perform(get("/api/publishers/me/stats")).andExpect(status().isUnauthorized());
    }

    @Test
    void aPageCannotExceedTheMaximumSize() throws Exception {
        anonymousMvc.perform(get("/api/publishers/me/stats").param("size", "5000")
                        .with(asPublisher(activePublisher())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }
}