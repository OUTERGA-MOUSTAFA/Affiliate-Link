package com.affiliateLink.integration;

import static com.affiliateLink.ProblemDetailMatchers.detail;
import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

/**
 * Feature 1 · Rejoindre une campagne : scénarios 1.1 et 1.2 du brief, de la requête HTTP à PostgreSQL.
 * Amine : publisher actif · Nora : publisher PENDING · Salma : advertiser propriétaire de « Crème solaire ».
 */
class ParticipationJourneyIT extends AbstractIntegrationTest {

    private long salma;
    private long cremeSolaire;
    private long amine;

    @BeforeEach
    void givenSalmaHasAnActiveCampaignAndAmineIsAnActivePublisher() throws Exception {
        salma = activeAdvertiser("Salma Cosmetics");
        cremeSolaire = activeCampaign(salma, "Crème solaire");
        amine = activePublisher();
    }

    // ---------- Scénario 1.1 : rejoindre une campagne ----------

    @Test
    void amineJoinsCremeSolaireAndReceivesAUniqueAffiliateLink() throws Exception {
        String json = join(cremeSolaire, amine)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.campaignId").value(cremeSolaire))
                .andExpect(jsonPath("$.code").value(matchesPattern("[0-9A-Za-z]{10}")))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn().getResponse().getContentAsString();

        String code = JsonPath.read(json, "$.code");
        join(cremeSolaire, amine); // ne doit rien changer (vérifié en 1.2 #2), ici seul le lien compte
        assertThat((String) JsonPath.read(json, "$.link")).endsWith("/r/" + code);
    }

    @Test
    void twoPublishersGetTwoDifferentLinks() throws Exception {
        long youssef = activePublisher();

        String first = JsonPath.read(join(cremeSolaire, amine).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.code");
        String second = JsonPath.read(join(cremeSolaire, youssef).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.code");

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void withARealTokenThePublisherIdComesFromTheJwt() throws Exception {
        String email = uniqueEmail();
        long karimaId = createPublisher(email);
        setProfileStatus(karimaId, "ACTIVE");

        anonymousMvc.perform(post("/api/campaigns/{campaignId}/participations", cremeSolaire)
                        .header("Authorization", "Bearer " + accessTokenOf(email)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.link", endsWith(codeOf(cremeSolaire, karimaId))));
    }

    // ---------- Scénario 1.2 : les règles de participation ----------

    @Test
    void noraWhoIsPendingCannotJoin() throws Exception {
        long nora = createPublisher(uniqueEmail()); // PENDING : jamais activée

        join(cremeSolaire, nora)
                .andExpect(problem(HttpStatus.CONFLICT))
                .andExpect(detail("Seul un publisher actif peut participer"));
        assertThat(participationsOf(cremeSolaire, nora)).isZero();
    }

    @Test
    void amineCannotJoinCremeSolaireASecondTime() throws Exception {
        join(cremeSolaire, amine).andExpect(status().isCreated());

        join(cremeSolaire, amine)
                .andExpect(problem(HttpStatus.CONFLICT))
                .andExpect(detail("Une seule participation par campagne"));
    }

    @Test
    void salmaWhoIsAnAdvertiserCannotJoin() throws Exception {
        anonymousMvc.perform(post("/api/campaigns/{campaignId}/participations", cremeSolaire)
                        .with(asAdvertiser(salma)))
                .andExpect(problem(HttpStatus.FORBIDDEN))
                .andExpect(detail("Accès refusé"));
        assertThat(count("SELECT COUNT(*) FROM affiliate_participations")).isZero();
    }

    @Test
    void amineCannotJoinAPausedCampaign() throws Exception {
        long serumEclat = activeCampaign(salma, "Sérum éclat");
        changeCampaignStatus(serumEclat, "PAUSED");

        join(serumEclat, amine)
                .andExpect(problem(HttpStatus.CONFLICT))
                .andExpect(detail("La campagne n'est pas active"));
        assertThat(participationsOf(serumEclat, amine)).isZero();
    }

    // ---------- Cas limites ----------

    @Test
    void anUnknownCampaignIsNotFound() throws Exception {
        join(999_999L, amine)
                .andExpect(problem(HttpStatus.NOT_FOUND))
                .andExpect(detail("Campagne introuvable"));
    }

    @Test
    void withoutATokenTheRequestIsUnauthorized() throws Exception {
        anonymousMvc.perform(post("/api/campaigns/{campaignId}/participations", cremeSolaire))
                .andExpect(problem(HttpStatus.UNAUTHORIZED));
        assertThat(count("SELECT COUNT(*) FROM affiliate_participations")).isZero();
    }

    // ---------- helpers ----------

    private ResultActions join(long campaignId, long publisherId) throws Exception {
        return anonymousMvc.perform(post("/api/campaigns/{campaignId}/participations", campaignId)
                .with(asPublisher(publisherId)));
    }

    /** Une offre par campagne : une offre n'a qu'une campagne ACTIVE à la fois (uq_offer_one_active_campaign). */
    private long activeCampaign(long advertiserId, String name) throws Exception {
        long offerId = createOffer(advertiserId, name, "BEAUTY");
        long campaignId = createCampaign(offerId, name);
        changeCampaignStatus(campaignId, "ACTIVE");
        return campaignId;
    }

    private long participationsOf(long campaignId, long publisherId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM affiliate_participations WHERE campaign_id = ? AND publisher_id = ?",
                Long.class, campaignId, publisherId);
    }

    private String codeOf(long campaignId, long publisherId) {
        return jdbcTemplate.queryForObject(
                "SELECT code FROM affiliate_participations WHERE campaign_id = ? AND publisher_id = ?",
                String.class, campaignId, publisherId);
    }
}