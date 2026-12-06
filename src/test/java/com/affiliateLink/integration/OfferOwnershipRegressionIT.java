package com.affiliateLink.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.jayway.jsonpath.JsonPath;

/**
 * Non-régression du bug du staging (AF-XXX) : création d'offre au nom d'un autre advertiser.
 *
 * <p><b>Reproduction</b> : l'advertiser A se connecte, puis POST /api/offres avec
 * {"advertiserId": <id de B>, ...} et le token de A.
 * <p><b>Attendu</b> : l'offre appartient à A (le propriétaire du token).
 * <p><b>Obtenu avant correctif</b> : 201 et l'offre appartenait à B ; le serveur faisait
 * confiance à advertiserId envoyé par le client (IDOR / OWASP API1:2023 BOLA).
 * <p><b>Correctif</b> : advertiserId retiré d'OfferCreateRequest, lu depuis le token
 * (@AuthenticationPrincipal CurrentProfile).
 */
class OfferOwnershipRegressionIT extends AbstractIntegrationTest {

    private long attacker;
    private long victim;
    private String attackerToken;

    @BeforeEach
    void twoActiveAdvertisers() throws Exception {
        String email = uniqueEmail();
        attacker = createAdvertiser(email, "Attacker");
        setProfileStatus(attacker, "ACTIVE");
        attackerToken = accessTokenOf(email);          // vrai login, vrai JWT : comme en staging

        victim = activeAdvertiser("Victim");
    }

    private String createOfferClaimingToBe(long advertiserIdInBody) throws Exception {
        return anonymousMvc.perform(post("/api/offres")
                        .header("Authorization", "Bearer " + attackerToken)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"advertiserId":%d,"title":"Usurpation","description":"d",
                                 "landingUrl":"https://example.com","niche":"TECH","tags":[]}
                                """.formatted(advertiserIdInBody)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private long ownerIn(String json) {
        return JsonPath.<Number>read(json, "$.advertiserId").longValue();
    }

    @Test
    void anotherAdvertisersIdInTheBodyIsNeverUsed() throws Exception {
        String json = createOfferClaimingToBe(victim);

        assertThat(ownerIn(json)).isEqualTo(attacker);
        assertThat(count("SELECT COUNT(*) FROM offer_offers WHERE advertiser_id = " + victim)).isZero();
        assertThat(count("SELECT COUNT(*) FROM offer_offers WHERE advertiser_id = " + attacker)).isEqualTo(1);
    }

    @Test
    void anUnknownIdInTheBodyIsNeverUsedEither() throws Exception {
        // variante : un id qui n'existe pas ne doit ni créer d'offre orpheline ni changer le propriétaire
        String json = createOfferClaimingToBe(999_999L);

        assertThat(ownerIn(json)).isEqualTo(attacker);
        assertThat(count("SELECT COUNT(*) FROM offer_offers WHERE advertiser_id = 999999")).isZero();
    }
        @Test
    void anAccessTokenIssuedBeforeSuspensionCannotCreateOffers() throws Exception {
        // le token a été obtenu AVANT la suspension (@BeforeEach) et reste valide jusqu'à 15 min
        setProfileStatus(attacker, "SUSPENDED");

        anonymousMvc.perform(post("/api/offres")
                        .header("Authorization", "Bearer " + attackerToken)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title":"Après suspension","description":"d",
                                 "landingUrl":"https://example.com","niche":"TECH","tags":[]}
                                """))
                .andExpect(status().isConflict());

        assertThat(count("SELECT COUNT(*) FROM offer_offers WHERE advertiser_id = " + attacker)).isZero();
    }
}