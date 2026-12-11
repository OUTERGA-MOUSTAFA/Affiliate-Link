package com.affiliateLink.affiliate.internal.controller;

import static com.affiliateLink.ProblemDetailMatchers.detail;
import static com.affiliateLink.ProblemDetailMatchers.detailContains;
import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.affiliateLink.affiliate.internal.entity.Commission;
import com.affiliateLink.affiliate.internal.service.CommissionReviewService;
import com.affiliateLink.common.InvalidStatusTransitionException;
import com.affiliateLink.common.ResourceNotFoundException;

@WebMvcTest(CommissionController.class)
@AutoConfigureMockMvc(addFilters = false) // contrôleur seul : rôle et propriété testés dans CommissionReviewAccessIT
class CommissionControllerIT {

    private static final long CMD_1002 = 15L;

    @Autowired MockMvc mockMvc;
    @MockitoBean CommissionReviewService commissionReviewService;

    // ---------- valider ----------

    @Test
    void validatingReturns200WithTheValidatedCommission() throws Exception {
        Commission commission = pending();
        commission.validate();
        when(commissionReviewService.validate(CMD_1002)).thenReturn(commission);

        mockMvc.perform(patch("/api/commissions/{id}/validate", CMD_1002))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(15))
                .andExpect(jsonPath("$.status").value("VALIDEE"))
                .andExpect(jsonPath("$.amount").value(50.00))
                .andExpect(jsonPath("$.reason").doesNotExist())
                .andExpect(jsonPath("$.participationId").doesNotExist());
    }

    // ---------- refuser ----------

    @Test
    void refusingReturns200WithTheReason() throws Exception {
        Commission commission = pending();
        commission.refuse("commande annulée");
        when(commissionReviewService.refuse(CMD_1002, "commande annulée")).thenReturn(commission);

        refuse("""
                {"reason":"commande annulée"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUSEE"))
                .andExpect(jsonPath("$.reason").value("commande annulée"));

        verify(commissionReviewService).refuse(CMD_1002, "commande annulée");
    }

    @Test
    void aRefusalWithABlankReasonIs400AndTheServiceIsNotCalled() throws Exception {
        refuse("""
                {"reason":"   "}""")
                .andExpect(problem(HttpStatus.BAD_REQUEST))
                .andExpect(detailContains("reason"));
        verifyNoInteractions(commissionReviewService);
    }

    @Test
    void aRefusalWithoutReasonIs400() throws Exception {
        refuse("{}").andExpect(problem(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(commissionReviewService);
    }

    @Test
    void aReasonLongerThan255CharactersIs400() throws Exception {
        refuse("{\"reason\":\"" + "x".repeat(256) + "\"}").andExpect(problem(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(commissionReviewService);
    }

    // ---------- refus du service : ProblemDetail ----------

    @Test
    void anUnknownCommissionIs404() throws Exception {
        when(commissionReviewService.validate(CMD_1002)).thenThrow(new ResourceNotFoundException("Commission introuvable"));

        mockMvc.perform(patch("/api/commissions/{id}/validate", CMD_1002))
                .andExpect(problem(HttpStatus.NOT_FOUND))
                .andExpect(detail("Commission introuvable"));
    }

    @Test
    void validatingARefusedCommissionIs409() throws Exception {
        when(commissionReviewService.validate(CMD_1002))
                .thenThrow(new InvalidStatusTransitionException("Une commission REFUSEE ne peut plus passer à VALIDEE"));

        mockMvc.perform(patch("/api/commissions/{id}/validate", CMD_1002))
                .andExpect(problem(HttpStatus.CONFLICT));
    }

    // ---------- helpers ----------

    private ResultActions refuse(String json) throws Exception {
        return mockMvc.perform(patch("/api/commissions/{id}/refuse", CMD_1002)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static Commission pending() {
        Commission commission = new Commission(1L, UUID.randomUUID(), 43L, new BigDecimal("50.00"),
                LocalDateTime.of(2026, 12, 11, 12, 0));
        ReflectionTestUtils.setField(commission, "id", CMD_1002);
        return commission;
    }
}