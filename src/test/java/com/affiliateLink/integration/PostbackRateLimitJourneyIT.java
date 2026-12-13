package com.affiliateLink.integration;

import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

import com.affiliateLink.MutableClock;

/**
 * Feature 7 · Limitation du débit du postback : scénario 7.1, de la requête HTTP à PostgreSQL.
 * Limite de 5 déclarations par minute (démonstration) ; horloge pilotée pour avancer d'une minute sans attendre.
 */
@TestPropertySource(properties = "affiliate.postback.rate-limit-per-minute=5")
@Import(PostbackRateLimitJourneyIT.ControlledClock.class)
class PostbackRateLimitJourneyIT extends AbstractIntegrationTest {

    /** Remplace la Clock du contexte : limiteur, clics, postbacks et commissions avancent ensemble. */
    @TestConfiguration
    static class ControlledClock {
        @Bean
        @Primary
        MutableClock controlledClock() {
                       return new MutableClock(Instant.now());
        }
    }

    @Autowired MutableClock clock;

    private long salma;
    private long karim;
    private UUID cremeSolaireClick;
    private UUID basketsClick;

    @BeforeEach
    void givenSalmaAlreadyDeclaredCmd1001() throws Exception {
        clock.advance(Duration.ofMinutes(1));   // les fenêtres d'un test précédent sont closes

        salma = activeAdvertiser("Salma Cosmetics");
        karim = activeAdvertiser("Karim Sport");
        long amine = activePublisher();
        long cremeSolaire = activeCampaign(salma, "Crème solaire", "CPA_FIXED", "50.00");
        long baskets = activeCampaign(karim, "Baskets", "CPA_FIXED", "30.00");
        cremeSolaireClick = clickOn(joinAndGetCode(cremeSolaire, amine));
        basketsClick = clickOn(joinAndGetCode(baskets, amine));

        declare(salma, cremeSolaireClick, "CMD-1001").andExpect(status().isCreated());   // scénario 3.1
        clock.advance(Duration.ofMinutes(1));   // cette déclaration ne compte pas dans la minute du scénario
    }

    // ---------- 7.1.1 : 5 fois 200 ----------

    @Test
    void salmaSendsCmd1001AgainFiveTimesAndGets200EachTime() throws Exception {
        for (int i = 0; i < 5; i++) {
            declare(salma, cremeSolaireClick, "CMD-1001").andExpect(status().isOk());
        }

        assertThat(conversions()).isEqualTo(1);   // idempotence : aucune nouvelle conversion
    }

    // ---------- 7.1.2 : la sixième, 429 avec Retry-After, non traitée ----------

    @Test
    void theSixthDeclarationOfTheMinuteIs429WithRetryAfterAndIsNotTreated() throws Exception {
        sendFive(salma);
        clock.advance(Duration.ofSeconds(12));

        declare(salma, cremeSolaireClick, "CMD-1002")
                .andExpect(problem(HttpStatus.TOO_MANY_REQUESTS))
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "48"));

        assertThat(conversionsFor("CMD-1002")).isZero();   // « la déclaration n'est pas traitée »
    }

    // ---------- 7.1.3 : Karim n'est pas bloqué ----------

    @Test
    void karimIsNotBlockedBySalmasLimit() throws Exception {
        sendFive(salma);
        declare(salma, cremeSolaireClick, "CMD-1001").andExpect(status().isTooManyRequests());

        declare(karim, basketsClick, "BSK-2001").andExpect(status().isCreated());

        assertThat(conversionsFor("BSK-2001")).isEqualTo(1);
    }

    // ---------- 7.1.4 : de nouveau 200 après la fenêtre ----------

    @Test
    void aMinuteLaterSalmaGets200Again() throws Exception {
        sendFive(salma);
        declare(salma, cremeSolaireClick, "CMD-1001").andExpect(status().isTooManyRequests());

        clock.advance(Duration.ofMinutes(1));

        declare(salma, cremeSolaireClick, "CMD-1001").andExpect(status().isOk());
    }

    // ---------- au-delà du brief ----------

    @Test
    void aPublisherIsNotRateLimitedButStillRefused() throws Exception {
        long amine = jdbcTemplate.queryForObject(
                "SELECT publisher_id FROM affiliate_participations LIMIT 1", Long.class);

        for (int i = 0; i < 10; i++) {
            anonymousMvc.perform(post("/api/postbacks").with(asPublisher(amine))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(cremeSolaireClick, "CMD-1001")))
                    .andExpect(problem(HttpStatus.FORBIDDEN));   // jamais 429 : il n'est pas compté
        }
    }

    // ---------- helpers ----------

    private void sendFive(long advertiser) throws Exception {
        for (int i = 0; i < 5; i++) {
            declare(advertiser, cremeSolaireClick, "CMD-1001").andExpect(status().isOk());
        }
    }

    private ResultActions declare(long advertiser, UUID clickId, String orderId) throws Exception {
        return anonymousMvc.perform(post("/api/postbacks").with(asAdvertiser(advertiser))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(clickId, orderId)));
    }

    private static String json(UUID clickId, String orderId) {
        return """
                {"clickId":"%s","orderId":"%s","type":"SALE"}""".formatted(clickId, orderId);
    }

    private long conversions() {
        return count("SELECT COUNT(*) FROM affiliate_conversions");
    }

    private long conversionsFor(String orderId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM affiliate_conversions WHERE order_id = ?",
                Long.class, orderId);
    }
}