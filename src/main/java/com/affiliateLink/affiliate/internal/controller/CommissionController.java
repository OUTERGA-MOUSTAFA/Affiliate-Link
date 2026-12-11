package com.affiliateLink.affiliate.internal.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.affiliateLink.affiliate.internal.dto.CommissionResponse;
import com.affiliateLink.affiliate.internal.dto.RefuseCommissionRequest;
import com.affiliateLink.affiliate.internal.service.CommissionReviewService;

import jakarta.validation.Valid;

/**
 * Décision de l'advertiser sur une commission (US5).
 * Seul l'advertiser de la campagne décide : rôle et propriété vérifiés par @PreAuthorize.
 */
@RestController
@RequestMapping("/api/commissions")
public class CommissionController {

    private final CommissionReviewService commissionReviewService;

    public CommissionController(CommissionReviewService commissionReviewService) {
        this.commissionReviewService = commissionReviewService;
    }

    /** EN_ATTENTE → VALIDEE (scénario 5.1). */
    @PatchMapping("/{id}/validate")
    @PreAuthorize("hasRole('ADVERTISER') and @affiliateSecurity.isCommissionOwner(#id, principal)")
    public CommissionResponse validate(@PathVariable Long id) {
        return CommissionResponse.from(commissionReviewService.validate(id));
    }

    /** EN_ATTENTE → REFUSEE avec un motif ; le montant est rendu au budget (scénario 5.2.4). */
    @PatchMapping("/{id}/refuse")
    @PreAuthorize("hasRole('ADVERTISER') and @affiliateSecurity.isCommissionOwner(#id, principal)")
    public CommissionResponse refuse(@PathVariable Long id, @Valid @RequestBody RefuseCommissionRequest request) {
        return CommissionResponse.from(commissionReviewService.refuse(id, request.reason()));
    }
}