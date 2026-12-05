package com.affiliateLink.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

/** GET /api/advertisers et /api/publishers : réservés à ADMIN (403 pour les autres rôles, 401 anonyme). */
class ProfileListAccessIT extends AbstractIntegrationTest {

    private static final String[] LISTS = {"/api/advertisers", "/api/publishers"};

    private String activeAdvertiserToken() throws Exception {
        String email = uniqueEmail();
        setProfileStatus(createAdvertiser(email, "Brand"), "ACTIVE");
        return accessTokenOf(email);
    }

    private String activePublisherToken() throws Exception {
        String email = uniqueEmail();
        setProfileStatus(createPublisher(email), "ACTIVE");
        return accessTokenOf(email);
    }

    private void isForbidden(String token) throws Exception {
        for (String url : LISTS) {
            anonymousMvc.perform(get(url).header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void anAdminCanListProfiles() throws Exception {
        // mockMvc est authentifié en ADMIN (vrai login admin : US-11)
        for (String url : LISTS) {
            mockMvc.perform(get(url)).andExpect(status().isOk());
        }
    }

    @Test
    void anAdvertiserCannotListProfiles() throws Exception {
        isForbidden(activeAdvertiserToken());
    }

    @Test
    void aPublisherCannotListProfiles() throws Exception {
        isForbidden(activePublisherToken());
    }

    @Test
    void anAnonymousVisitorCannotListProfiles() throws Exception {
        for (String url : LISTS) {
            anonymousMvc.perform(get(url)).andExpect(status().isUnauthorized());
        }
    }
}