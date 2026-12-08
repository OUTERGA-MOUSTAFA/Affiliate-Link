package com.affiliateLink.integration;

import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Feature 2 · Clic et redirection : scénarios 2.1 et 2.2 du brief, de la requête HTTP à PostgreSQL.
 * Amine participe à « Crème solaire » de Salma ; le visiteur clique sans compte ni token.
 */
class RedirectJourneyIT extends AbstractIntegrationTest {

    private static final String VISITOR_IP = "196.200.10.1";
    private static final String OTHER_VISITOR_IP = "41.92.5.17";
    /** landingUrl des offres créées par AbstractIntegrationTest.postOffer */
    private static final String LANDING_URL = "https://example.com";

    private String amineLink;

    @BeforeEach
    void givenAmineParticipatesInCremeSolaire() throws Exception {
        long salma = activeAdvertiser("Salma Cosmetics");
        long cremeSolaire = activeCampaign(salma, "Crème solaire");
        long amine = activePublisher();
        join(cremeSolaire, amine).andExpect(status().isCreated());
        amineLink = codeOf(cremeSolaire, amine);
    }

    // ---------- Scénario 2.1 : un clic sur le lien d'Amine ----------

    @Test
    void aVisitorOpensAminesLinkAndIsRedirectedWithAClickId() throws Exception {
        UUID clickId = redirectedClickId(amineLink, VISITOR_IP);

        assertThat(count("SELECT COUNT(*) FROM affiliate_clicks")).isEqualTo(1);
        assertThat(isBillable(clickId)).isTrue();
    }

    @Test
    void aLinkWhoseCodeDoesNotExistIsA404AndNoClickIsSaved() throws Exception {
        open("inconnu00", VISITOR_IP)
                .andExpect(problem(HttpStatus.NOT_FOUND));

        assertThat(count("SELECT COUNT(*) FROM affiliate_clicks")).isZero();
    }

    // ---------- Scénario 2.2 : des clics répétés ----------

    @Test
    void theSameVisitorTwoMinutesLaterIsRedirectedButNotBillable() throws Exception {
        UUID first = redirectedClickId(amineLink, VISITOR_IP);
        minutesPass(2);

        UUID second = redirectedClickId(amineLink, VISITOR_IP);

        assertThat(second).isNotEqualTo(first);          // un nouveau aff_click_id
        assertThat(isBillable(first)).isTrue();
        assertThat(isBillable(second)).isFalse();        // enregistré, mais non facturable
        assertThat(count("SELECT COUNT(*) FROM affiliate_clicks")).isEqualTo(2);
    }

    @Test
    void theSameVisitorFifteenMinutesAfterTheFirstClickIsBillableAgain() throws Exception {
        redirectedClickId(amineLink, VISITOR_IP);        // 0 min  : facturable
        minutesPass(2);
        redirectedClickId(amineLink, VISITOR_IP);        // 2 min  : non facturable
        minutesPass(13);

        UUID third = redirectedClickId(amineLink, VISITOR_IP);   // 15 min : le délai de 10 minutes est passé

        assertThat(isBillable(third)).isTrue();
        assertThat(count("SELECT COUNT(*) FROM affiliate_clicks")).isEqualTo(3);
        assertThat(count("SELECT COUNT(*) FROM affiliate_clicks WHERE billable")).isEqualTo(2);
    }

    @Test
    void anotherVisitorTwoMinutesLaterIsBillable() throws Exception {
        redirectedClickId(amineLink, VISITOR_IP);
        minutesPass(2);

        UUID other = redirectedClickId(amineLink, OTHER_VISITOR_IP);

        assertThat(isBillable(other)).isTrue();          // la règle est « par adresse IP et par lien »
    }

    // ---------- Aucune adresse IP en clair ----------

    @Test
    void noIpAddressIsStoredInClear() throws Exception {
        redirectedClickId(amineLink, VISITOR_IP);
        redirectedClickId(amineLink, OTHER_VISITOR_IP);

        // ni dans ip_hash, ni dans aucune autre colonne de la ligne
        assertThat(rowsContaining(VISITOR_IP)).isZero();
        assertThat(rowsContaining(OTHER_VISITOR_IP)).isZero();

        // une empreinte HMAC-SHA256 : 64 caractères hexadécimaux, une par visiteur
        assertThat(count("SELECT COUNT(*) FROM affiliate_clicks WHERE ip_hash !~ '^[0-9a-f]{64}$'")).isZero();
        assertThat(count("SELECT COUNT(DISTINCT ip_hash) FROM affiliate_clicks")).isEqualTo(2);
    }

    // ---------- helpers ----------

    /** Le visiteur ouvre le lien depuis l'adresse IP donnée, sans token. */
    private ResultActions open(String code, String ip) throws Exception {
        return anonymousMvc.perform(get("/r/{code}", code).with(request -> {
            request.setRemoteAddr(ip);// toujour 127.0.0.1
            return request;
        }));
    }

    /** Ouvre le lien, vérifie le 302 vers la page de l'offre et renvoie l'aff_click_id. */
    private UUID redirectedClickId(String code, String ip) throws Exception {
        String location = open(code, ip)
                .andExpect(status().isFound())
                .andReturn().getResponse().getHeader(HttpHeaders.LOCATION);

        assertThat(location).startsWith(LANDING_URL + "?aff_click_id=");
        String clickId = UriComponentsBuilder.fromUriString(location).build()
                .getQueryParams().getFirst("aff_click_id");
        return UUID.fromString(clickId);   // échoue si l'identifiant n'est pas un UUID
    }

    private boolean isBillable(UUID clickId) {
        return jdbcTemplate.queryForObject(
                "SELECT billable FROM affiliate_clicks WHERE id = ?", Boolean.class, clickId);
    }

    /** Fait passer le temps sans attendre : recule la date de tous les clics déjà enregistrés. */
    private void minutesPass(int minutes) {
        jdbcTemplate.update(
                "UPDATE affiliate_clicks SET created_at = created_at - (? * INTERVAL '1 minute')", minutes);
    }

    /** Nombre de lignes de affiliate_clicks dont une colonne, quelle qu'elle soit, contient ce texte. */
    private long rowsContaining(String text) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM affiliate_clicks c WHERE CAST(c AS text) LIKE '%' || ? || '%'",
                Long.class, text);
    }
}