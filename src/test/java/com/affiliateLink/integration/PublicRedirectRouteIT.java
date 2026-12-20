package com.affiliateLink.integration;

import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** La route /r/{code} est publique en GET uniquement ; le reste de l'API reste protégé. */
class PublicRedirectRouteIT extends AbstractIntegrationTest {

    @Test
    void anAnonymousVisitorReachesTheRouteAndGetsA404NotA401() throws Exception {
        anonymousMvc.perform(get("/api/r/{code}", "inconnu00"))
                .andExpect(problem(HttpStatus.NOT_FOUND));
    }

    @Test
    void onlyGetIsOpen() throws Exception {
        anonymousMvc.perform(post("/api/r/{code}", "inconnu00"))
                .andExpect(problem(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void aDeeperPathIsNotOpen() throws Exception {
        anonymousMvc.perform(get("/api/r/{code}/autre", "inconnu00"))
                .andExpect(problem(HttpStatus.UNAUTHORIZED));
    }

    // ---------- avec un vrai lien d'affiliation ----------

    @Test
    void anAnonymousVisitorIsRedirectedWith302() throws Exception {
        String code = codeOfAJoinedCampaign();

        anonymousMvc.perform(get("/api/r/{code}", code))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", startsWith("https://example.com?aff_click_id=")));

        assertThat(count("SELECT COUNT(*) FROM affiliate_clicks")).isEqualTo(1);
    }

    @Test
    void anInactiveParticipationIsA404AndNoClickIsSaved() throws Exception {
        String code = codeOfAJoinedCampaign();
        jdbcTemplate.update("UPDATE affiliate_participations SET active = false WHERE code = ?", code);

        anonymousMvc.perform(get("/api/r/{code}", code))
                .andExpect(problem(HttpStatus.NOT_FOUND))
                .andExpect(header().doesNotExist("Location"));

        assertThat(count("SELECT COUNT(*) FROM affiliate_clicks")).isZero();
    }

    /** Salma a une campagne ACTIVE (landingUrl https://example.com) et Amine l'a rejointe. */
    private String codeOfAJoinedCampaign() throws Exception {
        long salma = activeAdvertiser("Salma Cosmetics");
        long cremeSolaire = activeCampaign(salma, "Crème solaire");
        long amine = activePublisher();
        join(cremeSolaire, amine).andExpect(status().isCreated());
        return codeOf(cremeSolaire, amine);
    }
}