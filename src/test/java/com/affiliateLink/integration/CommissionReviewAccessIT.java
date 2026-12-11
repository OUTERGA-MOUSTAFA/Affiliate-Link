package com.affiliateLink.integration;

import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

/** PATCH /api/commissions/{id}/validate|refuse : seul l'advertiser de la campagne décide. */
class CommissionReviewAccessIT extends AbstractIntegrationTest {

    private long salma;
    private long karim;
    private long amine;
    private long commission;   // CMD-1002, 50 MAD EN_ATTENTE sur « Crème solaire »

    @BeforeEach
    void givenSalmaDeclaredCmd1002OnAminesLink() throws Exception {
        salma = activeAdvertiser("Salma Cosmetics");
        karim = activeAdvertiser("Karim Sport");
        amine = activePublisher();
        long cremeSolaire = activeCampaign(salma, "Crème solaire", "CPA_FIXED", "50.00");
        UUID click = clickOn(joinAndGetCode(cremeSolaire, amine));

        anonymousMvc.perform(post("/api/postbacks").with(asAdvertiser(salma))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clickId":"%s","orderId":"CMD-1002","type":"SALE"}""".formatted(click)))
                .andExpect(status().isCreated());
        commission = jdbcTemplate.queryForObject("SELECT id FROM affiliate_commissions", Long.class);
    }

    @Test
    void salmaValidatesTheCommissionOfHerCampaign() throws Exception {
        anonymousMvc.perform(patch("/api/commissions/{id}/validate", commission).with(asAdvertiser(salma)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VALIDEE"));
    }

    @Test
    void amineCannotValidateHisOwnCommission() throws Exception {      // scénario 5.2.2
        anonymousMvc.perform(patch("/api/commissions/{id}/validate", commission).with(asPublisher(amine)))
                .andExpect(problem(HttpStatus.FORBIDDEN));

        assertThat(statusOf(commission)).isEqualTo("EN_ATTENTE");
    }

    @Test
    void karimCannotRefuseACommissionOfSalmasCampaign() throws Exception {   // scénario 5.2.3
        refuseAs(karim, commission).andExpect(problem(HttpStatus.FORBIDDEN));

        assertThat(statusOf(commission)).isEqualTo("EN_ATTENTE");
    }

    @Test
    void anUnknownCommissionIs404EvenForAnotherAdvertiser() throws Exception {
        refuseAs(karim, 999_999L).andExpect(problem(HttpStatus.NOT_FOUND));
    }

    @Test
    void withoutATokenTheRequestIsUnauthorized() throws Exception {
        anonymousMvc.perform(patch("/api/commissions/{id}/validate", commission))
                .andExpect(problem(HttpStatus.UNAUTHORIZED));
    }

    // ---------- helpers ----------

    private org.springframework.test.web.servlet.ResultActions refuseAs(long advertiser, long commissionId)
            throws Exception {
        return anonymousMvc.perform(patch("/api/commissions/{id}/refuse", commissionId).with(asAdvertiser(advertiser))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"reason":"commande annulée"}"""));
    }

    private String statusOf(long commissionId) {
        return jdbcTemplate.queryForObject("SELECT status FROM affiliate_commissions WHERE id = ?",
                String.class, commissionId);
    }
}