package com.affiliateLink.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** GET /api/advertisers/{id} et /api/publishers/{id} : soi-même ou ADMIN (données personnelles). */
class ProfileByIdAccessIT extends AbstractIntegrationTest {

    private long advertiser;
    private long otherAdvertiser;
    private long publisher;

    @BeforeEach
    void threeProfiles() throws Exception {
        advertiser = activeAdvertiser("Acme");
        otherAdvertiser = activeAdvertiser("Rival");
        publisher = activePublisher();
    }

    // ---------- soi-même : 200 ----------

    @Test
    void anAdvertiserReadsHisOwnProfile() throws Exception {
        anonymousMvc.perform(get("/api/advertisers/{id}", advertiser).with(asAdvertiser(advertiser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(advertiser));
    }

    @Test
    void aPublisherReadsHisOwnProfile() throws Exception {
        anonymousMvc.perform(get("/api/publishers/{id}", publisher).with(asPublisher(publisher)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(publisher));
    }

    // ---------- quelqu'un d'autre : 403 ----------

    @Test
    void anAdvertiserCannotReadAnotherAdvertiser() throws Exception {
        anonymousMvc.perform(get("/api/advertisers/{id}", otherAdvertiser).with(asAdvertiser(advertiser)))
                .andExpect(status().isForbidden());
    }

    @Test
    void anAdvertiserCannotReadAPublisher() throws Exception {
        anonymousMvc.perform(get("/api/publishers/{id}", publisher).with(asAdvertiser(advertiser)))
                .andExpect(status().isForbidden());
    }

    @Test
    void aPublisherCannotReadAnAdvertiser() throws Exception {
        anonymousMvc.perform(get("/api/advertisers/{id}", advertiser).with(asPublisher(publisher)))
                .andExpect(status().isForbidden());
    }

    // ---------- admin : tout, et 404 si inconnu ----------

    @Test
    void theAdminReadsAnyProfile() throws Exception {
        mockMvc.perform(get("/api/advertisers/{id}", advertiser)).andExpect(status().isOk());
        mockMvc.perform(get("/api/publishers/{id}", publisher)).andExpect(status().isOk());
    }

    @Test
    void theAdminGets404ForAnUnknownProfile() throws Exception {
        mockMvc.perform(get("/api/advertisers/{id}", 999_999)).andExpect(status().isNotFound());
    }

    // ---------- sans token : 401 ----------

    @Test
    void anAnonymousVisitorCannotReadAProfile() throws Exception {
        anonymousMvc.perform(get("/api/advertisers/{id}", advertiser)).andExpect(status().isUnauthorized());
    }

        @Test
    void aPublisherCannotReadAnotherPublisher() throws Exception {
        long otherPublisher = activePublisher();

        anonymousMvc.perform(get("/api/publishers/{id}", otherPublisher).with(asPublisher(publisher)))
                .andExpect(status().isForbidden());
    }

        @Test
    void withARealTokenAnAdvertiserReadsHisProfileButNotAnothers() throws Exception {
        String email = uniqueEmail();
        long me = createAdvertiser(email, "Me");
        setProfileStatus(me, "ACTIVE");
        String token = accessTokenOf(email);

        anonymousMvc.perform(get("/api/advertisers/{id}", me).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        anonymousMvc.perform(get("/api/advertisers/{id}", otherAdvertiser).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }
}