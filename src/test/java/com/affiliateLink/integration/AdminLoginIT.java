package com.affiliateLink.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;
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
    void aRealAdminActivatesSuspendsAndReactivatesAProfile() throws Exception {
        String email = uniqueEmail();
        activeAdmin(email);
        String token = accessTokenOf(email);
        long advertiser = createAdvertiser(uniqueEmail(), "Acme");          // PENDING

        for (String[] step : new String[][] { { "ACTIVE", "ACTIVE" },       // activate
                                              { "SUSPENDED", "SUSPENDED" }, // suspend
                                              { "ACTIVE", "ACTIVE" } }) {   // reactivate
            anonymousMvc.perform(patch("/api/admin/profiles/{id}/status", advertiser)
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + step[0] + "\"}"))
                    .andExpect(status().isNoContent());
            assertThat(count("SELECT COUNT(*) FROM profile_profiles WHERE status = '" + step[1] + "' AND id = " + advertiser))
                    .isEqualTo(1);
        }
    }

    
    @Test
    void anAdminCannotSuspendHisOwnAccount() throws Exception {
        String email = uniqueEmail();
        long adminId = activeAdmin(email);
        String token = accessTokenOf(email);

        anonymousMvc.perform(patch("/api/admin/profiles/{id}/status", adminId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isConflict());

        // toujours actif, et sa session fonctionne encore
        assertThat(count("SELECT COUNT(*) FROM profile_profiles WHERE status = 'ACTIVE' AND id = " + adminId))
                .isEqualTo(1);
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