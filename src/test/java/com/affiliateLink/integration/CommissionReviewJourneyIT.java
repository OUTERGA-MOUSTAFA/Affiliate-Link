package com.affiliateLink.integration;

import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Feature 5 · Validation des commissions : scénarios 5.1 et 5.2 du brief, de la requête HTTP à PostgreSQL.
 * Salma : « Crème solaire » (CPA 50 MAD, budget 1 000 MAD) · Karim : autre advertiser · Amine : publisher.
 * Départ : la vente CMD-1001 du scénario 4.1 a créé une commission de 50 MAD (restant 950 MAD).
 */
class CommissionReviewJourneyIT extends AbstractIntegrationTest {

    private static final String COMMANDE_ANNULEE = "commande annulée";

    private long salma;
    private long karim;
    private long amine;
    private long cremeSolaire;
    private UUID visitorClick;
    private long cmd1001;        // commission de la vente CMD-1001

    @BeforeEach
    void givenTheSaleCmd1001OfScenario41() throws Exception {
        salma = activeAdvertiser("Salma Cosmetics");
        karim = activeAdvertiser("Karim Sport");
        amine = activePublisher();
        cremeSolaire = activeCampaign(salma, "Crème solaire", "CPA_FIXED", "50.00");
        visitorClick = clickOn(joinAndGetCode(cremeSolaire, amine));

        cmd1001 = declare("CMD-1001");
        assertThat(remaining()).isEqualByComparingTo("950.00");
    }

    // ---------- Scénario 5.1 : valider une commission ----------

    @Test
    void salmaValidatesTheCommissionOfCmd1001() throws Exception {
        validateAs(salma, cmd1001)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VALIDEE"))
                .andExpect(jsonPath("$.amount").value(50.00));

        assertThat(statusOf(cmd1001)).isEqualTo("VALIDEE");
        assertThat(remaining()).isEqualByComparingTo("950.00");   // le montant reste engagé : il sera payé
    }

    // ---------- Scénario 5.2 : refuser une commission ----------

    @Test
    void salmaDeclaresCmd1002AndTheBudgetDropsTo900() throws Exception {   // 5.2.1
        long cmd1002 = declare("CMD-1002");

        assertThat(statusOf(cmd1002)).isEqualTo("EN_ATTENTE");
        assertThat(amountOf(cmd1002)).isEqualByComparingTo("50.00");
        assertThat(remaining()).isEqualByComparingTo("900.00");
    }

    @Test
    void amineCannotValidateHisOwnCommission() throws Exception {          // 5.2.2
        long cmd1002 = declare("CMD-1002");

        anonymousMvc.perform(patch("/api/commissions/{id}/validate", cmd1002).with(asPublisher(amine)))
                .andExpect(problem(HttpStatus.FORBIDDEN));

        assertThat(statusOf(cmd1002)).isEqualTo("EN_ATTENTE");
        assertThat(remaining()).isEqualByComparingTo("900.00");
    }

    @Test
    void karimCannotRefuseACommissionOfSalmasCampaign() throws Exception { // 5.2.3
        long cmd1002 = declare("CMD-1002");

        refuseAs(karim, cmd1002).andExpect(problem(HttpStatus.FORBIDDEN));

        assertThat(statusOf(cmd1002)).isEqualTo("EN_ATTENTE");
        assertThat(remaining()).isEqualByComparingTo("900.00");            // rien n'est rendu
    }

    @Test
    void salmaRefusesCmd1002AndThe50MadAreGivenBack() throws Exception {   // 5.2.4
        long cmd1002 = declare("CMD-1002");

        refuseAs(salma, cmd1002)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUSEE"))
                .andExpect(jsonPath("$.reason").value(COMMANDE_ANNULEE));

        assertThat(statusOf(cmd1002)).isEqualTo("REFUSEE");
        assertThat(remaining()).isEqualByComparingTo("950.00");
    }

    @Test
    void salmaCannotValidateARefusedCommission() throws Exception {        // 5.2.5
        long cmd1002 = declare("CMD-1002");
        refuseAs(salma, cmd1002).andExpect(status().isOk());

        validateAs(salma, cmd1002).andExpect(problem(HttpStatus.CONFLICT));

        assertThat(statusOf(cmd1002)).isEqualTo("REFUSEE");
        assertThat(remaining()).isEqualByComparingTo("950.00");            // toujours 950 : rien n'est repris
    }

    // ---------- Au-delà du brief : un statut final ne bouge plus ----------

    @Test
    void refusingTwiceDoesNotGiveTheMoneyBackTwice() throws Exception {
        long cmd1002 = declare("CMD-1002");
        refuseAs(salma, cmd1002).andExpect(status().isOk());

        refuseAs(salma, cmd1002).andExpect(problem(HttpStatus.CONFLICT));

        assertThat(remaining()).isEqualByComparingTo("950.00");            // pas 1 000
    }

    @Test
    void aValidatedCommissionCannotBeRefused() throws Exception {
        validateAs(salma, cmd1001).andExpect(status().isOk());

        refuseAs(salma, cmd1001).andExpect(problem(HttpStatus.CONFLICT));

        assertThat(statusOf(cmd1001)).isEqualTo("VALIDEE");
        assertThat(remaining()).isEqualByComparingTo("950.00");
    }

    // ---------- helpers ----------

    /** Salma déclare la vente sur le clic du visiteur ; renvoie l'id de la commission créée. */
    private long declare(String orderId) throws Exception {
        String json = anonymousMvc.perform(post("/api/postbacks").with(asAdvertiser(salma))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clickId":"%s","orderId":"%s","type":"SALE"}""".formatted(visitorClick, orderId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long conversionId = ((Number) com.jayway.jsonpath.JsonPath.read(json, "$.id")).longValue();
        return jdbcTemplate.queryForObject("SELECT id FROM affiliate_commissions WHERE conversion_id = ?",
                Long.class, conversionId);
    }

    private ResultActions validateAs(long advertiser, long commissionId) throws Exception {
        return anonymousMvc.perform(patch("/api/commissions/{id}/validate", commissionId).with(asAdvertiser(advertiser)));
    }

    private ResultActions refuseAs(long advertiser, long commissionId) throws Exception {
        return anonymousMvc.perform(patch("/api/commissions/{id}/refuse", commissionId).with(asAdvertiser(advertiser))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"reason":"%s"}""".formatted(COMMANDE_ANNULEE)));
    }

    private String statusOf(long commissionId) {
        return jdbcTemplate.queryForObject("SELECT status FROM affiliate_commissions WHERE id = ?",
                String.class, commissionId);
    }

    private BigDecimal amountOf(long commissionId) {
        return jdbcTemplate.queryForObject("SELECT amount FROM affiliate_commissions WHERE id = ?",
                BigDecimal.class, commissionId);
    }

    private BigDecimal remaining() {
        return jdbcTemplate.queryForObject(
                "SELECT total - engaged FROM affiliate_campaign_budgets WHERE campaign_id = ?",
                BigDecimal.class, cremeSolaire);
    }
}