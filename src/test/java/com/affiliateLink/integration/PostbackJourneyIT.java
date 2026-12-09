package com.affiliateLink.integration;

import static com.affiliateLink.ProblemDetailMatchers.detail;
import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Feature 3 · Déclaration par postback : scénarios 3.1, 3.2 et 3.3 du brief, de
 * la requête HTTP à PostgreSQL.
 * Salma : « Crème solaire » (CPA 50 MAD) · Karim : « Baskets » · Amine :
 * publisher des deux campagnes.
 * Les clics viennent de la vraie route /r/{code} (feature 2).
 */
class PostbackJourneyIT extends AbstractIntegrationTest {

    private String salmaEmail;
    private long salma;
    private long amine;
    private UUID visitorClick; // le visiteur du scénario 2.1, sur le lien d'Amine pour « Crème solaire »
    private UUID basketsClick; // un clic sur le lien d'Amine pour « Baskets » de Karim

    @BeforeEach
    void givenTheVisitorOfScenario21ClickedOnAminesLink() throws Exception {
        salmaEmail = uniqueEmail();
        salma = createAdvertiser(salmaEmail, "Salma Cosmetics");
        setProfileStatus(salma, "ACTIVE");
        long karim = activeAdvertiser("Karim Sport");
        amine = activePublisher();

        long cremeSolaire = activeCampaign(salma, "Crème solaire", "CPA_FIXED", "50.00");
        long baskets = activeCampaign(karim, "Baskets", "CPA_FIXED", "30.00");

        visitorClick = clickOn(joinAndGetCode(cremeSolaire, amine));
        basketsClick = clickOn(joinAndGetCode(baskets, amine));
    }

    // ---------- Scénario 3.1 : déclarer une vente ----------

    @Test
    void salmaDeclaresTheSaleAndAConversionIsCreated() throws Exception {
        declare(salma, visitorClick, "CMD-1001", "SALE")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clickId").value(visitorClick.toString()))
                .andExpect(jsonPath("$.orderId").value("CMD-1001"))
                .andExpect(jsonPath("$.type").value("SALE"));

        assertThat(conversions()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM affiliate_conversions WHERE advertiser_id = ? AND click_id = ?",
                Long.class, salma, visitorClick)).isEqualTo(1);
    }

    @Test
    void withARealTokenTheAdvertiserComesFromTheJwt() throws Exception {
        anonymousMvc.perform(post("/api/postbacks")
                .header("Authorization", "Bearer " + accessTokenOf(salmaEmail))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(visitorClick, "CMD-1001", "SALE")))
                .andExpect(status().isCreated());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM affiliate_conversions WHERE advertiser_id = ?",
                Long.class, salma)).isEqualTo(1);
    }

    // ---------- Scénario 3.2 : une déclaration envoyée deux fois ----------

    @Test
    void salmaSendsExactlyTheSameDeclarationAgainAndNothingNewIsCreated() throws Exception {
        long first = idOf(declare(salma, visitorClick, "CMD-1001", "SALE").andExpect(status().isCreated()));

        long second = idOf(declare(salma, visitorClick, "CMD-1001", "SALE").andExpect(status().isOk()));

        assertThat(second).isEqualTo(first);
        assertThat(conversions()).isEqualTo(1);
    }

    @Test
    void aDeclarationSentAgainAfter30DaysIsStillAccepted() throws Exception {
        declare(salma, visitorClick, "CMD-1001", "SALE").andExpect(status().isCreated());
        clickIsOlderBy(visitorClick, 31);

        declare(salma, visitorClick, "CMD-1001", "SALE").andExpect(status().isOk()); // l'idempotence passe en premier

        assertThat(conversions()).isEqualTo(1);
    }

    // ---------- Scénario 3.3 : des déclarations refusées ----------

    @Test
    void aClickIdThatDoesNotExistIsA404AndNothingIsCreated() throws Exception {
        declare(salma, UUID.randomUUID(), "CMD-1001", "SALE")
                .andExpect(problem(HttpStatus.NOT_FOUND))
                .andExpect(detail("Clic introuvable"));

        assertThat(conversions()).isZero();
    }

    @Test
    void salmaCannotDeclareOnAClickOfKarimsBaskets() throws Exception {
        declare(salma, basketsClick, "CMD-1001", "SALE")
                .andExpect(problem(HttpStatus.FORBIDDEN));

        assertThat(conversions()).isZero();
    }

    @Test
    void aClickOlderThan30DaysIsA409() throws Exception {
        clickIsOlderBy(visitorClick, 31);

        declare(salma, visitorClick, "CMD-1001", "SALE")
                .andExpect(problem(HttpStatus.CONFLICT))
                .andExpect(detail("La fenêtre d'attribution est dépassée"));

        assertThat(conversions()).isZero();
    }

    @Test
    void aLeadOnTheCpaCampaignCremeSolaireIsA409() throws Exception {
        declare(salma, visitorClick, "INS-2001", "LEAD")
                .andExpect(problem(HttpStatus.CONFLICT));

        assertThat(conversions()).isZero();
    }

    @Test
    void amineWhoIsAPublisherCannotDeclareASale() throws Exception {
        anonymousMvc.perform(post("/api/postbacks").with(asPublisher(amine))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(visitorClick, "CMD-1001", "SALE")))
                .andExpect(problem(HttpStatus.FORBIDDEN));

        assertThat(conversions()).isZero();
    }

    // ---------- helpers ----------

    private ResultActions declare(long advertiserId, UUID clickId, String orderId, String type) throws Exception {
        return anonymousMvc.perform(post("/api/postbacks").with(asAdvertiser(advertiserId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(clickId, orderId, type)));
    }

    private static String json(UUID clickId, String orderId, String type) {
        return """
                {"clickId":"%s","orderId":"%s","type":"%s"}""".formatted(clickId, orderId, type);
    }

    private long conversions() {
        return count("SELECT COUNT(*) FROM affiliate_conversions");
    }

    /** Fait vieillir un clic sans attendre : recule sa date de « days » jours. */
    private void clickIsOlderBy(UUID clickId, int days) {
        jdbcTemplate.update("UPDATE affiliate_clicks SET created_at = created_at - (? * INTERVAL '1 day') WHERE id = ?",
                days, clickId);
    }
}