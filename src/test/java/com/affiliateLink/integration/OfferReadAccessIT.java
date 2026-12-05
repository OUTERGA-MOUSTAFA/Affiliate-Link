package com.affiliateLink.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** GET /api/offres/** : tout profil connecté lit, un anonyme reçoit 401. */
class OfferReadAccessIT extends AbstractIntegrationTest {

    private long offerId;

    @BeforeEach
    void anExistingOffer() throws Exception {
        offerId = createOffer(activeAdvertiser("Acme"), "Pro VPN", "TECH");
    }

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

    private void canRead(String token) throws Exception {
        anonymousMvc.perform(get("/api/offres").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        anonymousMvc.perform(get("/api/offres/{id}", offerId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void aPublisherCanReadOffers() throws Exception {
        canRead(activePublisherToken());
    }

    @Test
    void anAdvertiserCanReadOffers() throws Exception {
        canRead(activeAdvertiserToken());
    }

    @Test
    void anAdminCanReadOffers() throws Exception {
        // mockMvc est authentifié en ADMIN (pas encore d'entité Admin pour un vrai login : US-11)
        mockMvc.perform(get("/api/offres")).andExpect(status().isOk());
        mockMvc.perform(get("/api/offres/{id}", offerId)).andExpect(status().isOk());
    }

    @Test
    void anAnonymousVisitorCannotReadOffers() throws Exception {
        anonymousMvc.perform(get("/api/offres")).andExpect(status().isUnauthorized());
        anonymousMvc.perform(get("/api/offres/{id}", offerId)).andExpect(status().isUnauthorized());
    }
}