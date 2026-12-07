package com.affiliateLink.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

/** GET /api/profiles/me : le profil est résolu depuis le token, pour chaque rôle. */
class MeIT extends AbstractIntegrationTest {

    private void meIs(String token, long id, String role) throws Exception {
        anonymousMvc.perform(get("/api/profiles/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.role").value(role))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void anAdvertiserGetsHisProfile() throws Exception {
        String email = uniqueEmail();
        long id = createAdvertiser(email, "Acme");
        setProfileStatus(id, "ACTIVE");
        meIs(accessTokenOf(email), id, "ADVERTISER");
    }

    @Test
    void aPublisherGetsHisProfile() throws Exception {
        String email = uniqueEmail();
        long id = createPublisher(email);
        setProfileStatus(id, "ACTIVE");
        meIs(accessTokenOf(email), id, "PUBLISHER");
    }

    @Test
    void anAdminGetsHisProfile() throws Exception {
        String email = uniqueEmail();
        long id = activeAdmin(email);
        meIs(accessTokenOf(email), id, "ADMIN");
    }

    @Test
    void withoutATokenItReturns401() throws Exception {
        anonymousMvc.perform(get("/api/profiles/me")).andExpect(status().isUnauthorized());
    }
}