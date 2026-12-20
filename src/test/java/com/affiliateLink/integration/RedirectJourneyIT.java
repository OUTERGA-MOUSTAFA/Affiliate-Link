package com.affiliateLink.integration;

import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Feature 2 · Clic et redirection : scénarios 2.1 et 2.2 du brief, de la requête HTTP à PostgreSQL.
 * Amine participe à « Crème solaire » (feature 1). La page de l'offre est https://example.com.
 */
class RedirectJourneyIT extends AbstractIntegrationTest {

    private static final String VISITOR_IP = "196.200.10.1";
    private static final String OTHER_VISITOR_IP = "41.250.3.7";
    private static final Pattern REDIRECT =
            Pattern.compile("^https://example\\.com\\?aff_click_id=([0-9a-f-]{36})$");

    private long salma;
    private long cremeSolaire;
    private String amineCode;

    @BeforeEach
    void givenAmineParticipatesInCremeSolaire() throws Exception {
        salma = activeAdvertiser("Salma Cosmetics");
        cremeSolaire = activeCampaign(salma, "Crème solaire");
        amineCode = joinAndGetCode(cremeSolaire, activePublisher());
    }

    // ---------- Scénario 2.1 : un clic sur le lien d'Amine ----------

    @Test
    void aVisitorOpensAmineLinkAndIsRedirectedWithAClickId() throws Exception {
        String clickId = click(amineCode, VISITOR_IP);

        assertThat(clicks()).isEqualTo(1);
        assertThat(billable(clickId)).isTrue();
    }

    @Test
    void anUnknownCodeIsA404AndNoClickIsRecorded() throws Exception {
        anonymousMvc.perform(get("/api/r/{code}", "inconnu00").with(fromIp(VISITOR_IP)))
                .andExpect(problem(HttpStatus.NOT_FOUND));

        assertThat(clicks()).isZero();
    }

    @Test
    void aLinkWhoseCampaignIsPausedNoLongerRedirects() throws Exception {
        changeCampaignStatus(cremeSolaire, "PAUSED");

                anonymousMvc.perform(get("/api/r/{code}", amineCode).with(fromIp(VISITOR_IP)))
                .andExpect(problem(HttpStatus.NOT_FOUND))
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION));   // ← زيد هادا

        assertThat(clicks()).isZero();
    }

    // ---------- Scénario 2.2 : des clics répétés ----------

    @Test
    void theSameVisitor2MinutesLaterIsRedirectedButNotBilled() throws Exception {
        String first = click(amineCode, VISITOR_IP);
        ageClicksBy(2);

        String second = click(amineCode, VISITOR_IP);

        assertThat(second).isNotEqualTo(first);
        assertThat(billable(second)).isFalse();
        assertThat(clicks()).isEqualTo(2);
    }

    @Test
    void theSameVisitor15MinutesLaterIsBilledAgain() throws Exception {
        click(amineCode, VISITOR_IP);
        ageClicksBy(15);

        String later = click(amineCode, VISITOR_IP);

        assertThat(billable(later)).isTrue();
    }

    @Test
    void anotherVisitorWithinTheWindowIsBilled() throws Exception {
        click(amineCode, VISITOR_IP);
        ageClicksBy(2);

        String other = click(amineCode, OTHER_VISITOR_IP);

        assertThat(billable(other)).isTrue();
    }

    // ---------- Aucune IP en clair ----------

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void theVisitorIpIsNeverStoredNorLogged(CapturedOutput output) throws Exception {
        click(amineCode, VISITOR_IP);
        click(amineCode, OTHER_VISITOR_IP);

        List<String> hashes = jdbcTemplate.queryForList("SELECT ip_hash FROM affiliate_clicks", String.class);
        assertThat(hashes).hasSize(2)
                .allMatch(hash -> hash.matches("[0-9a-f]{64}"))
                .noneMatch(hash -> hash.contains(VISITOR_IP) || hash.contains(OTHER_VISITOR_IP));
        assertThat(hashes.get(0)).isNotEqualTo(hashes.get(1));
        assertThat(output).doesNotContain(VISITOR_IP).doesNotContain(OTHER_VISITOR_IP);
    }

    // ---------- helpers ----------

    /** Ouvre le lien, vérifie le 302 et renvoie l'aff_click_id de l'en-tête Location. */
    private String click(String code, String ip) throws Exception {
        String location = anonymousMvc.perform(get("/api/r/{code}", code).with(fromIp(ip)))
                .andExpect(status().isFound())
                .andReturn().getResponse().getHeader("Location");

        Matcher matcher = REDIRECT.matcher(location);
        assertThat(matcher.matches()).as("Location = %s", location).isTrue();
        return matcher.group(1);
    }

    /** Simule le temps qui passe : les clics déjà enregistrés reculent de {@code minutes}. */
    private void ageClicksBy(int minutes) {
        jdbcTemplate.update("UPDATE affiliate_clicks SET created_at = created_at - (? * INTERVAL '1 minute')", minutes);
    }

    private long clicks() {
        return count("SELECT COUNT(*) FROM affiliate_clicks");
    }

    private boolean billable(String clickId) {
        return jdbcTemplate.queryForObject("SELECT billable FROM affiliate_clicks WHERE id = ?",
                Boolean.class, UUID.fromString(clickId));
    }

    private static RequestPostProcessor fromIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}