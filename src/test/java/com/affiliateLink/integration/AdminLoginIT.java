package com.affiliateLink.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

import org.springframework.http.MediaType;

import org.junit.jupiter.api.Test;

/** Un vrai admin (entité Admin) se connecte et obtient un token ADMIN. */
class AdminLoginIT extends AbstractIntegrationTest {

    @Test
    void anActiveAdminLogsInAndReachesAdminOnlyRoutes() throws Exception {
        String email = uniqueEmail();
        activeAdmin(email);

        String token = accessTokenOf(email);

        anonymousMvc.perform(get("/api/advertisers").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void aRealAdminCanSuspendAnAccount() throws Exception {
        String email = uniqueEmail();
        activeAdmin(email);
        String token = accessTokenOf(email);
        long advertiser = activeAdvertiser("Acme");

        anonymousMvc.perform(patch("/api/admin/profiles/{id}/status", advertiser)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isNoContent());
    }
}