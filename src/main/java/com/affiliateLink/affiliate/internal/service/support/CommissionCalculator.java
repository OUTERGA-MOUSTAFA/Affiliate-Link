package com.affiliateLink.affiliate.internal.service.support;

import java.math.BigDecimal;

import org.springframework.stereotype.Component;

import com.affiliateLink.common.ConflictException;
import com.affiliateLink.offer.CampaignInfo;

/**
 * Montant d'une commission selon le modèle de rémunération de la campagne.
 * CPC, CPL et CPA_FIXED : le montant fixe de la campagne (payoutValue).
 * CPA_PERCENT : refusé tant que le postback ne transmet pas le montant de la commande.
 */
@Component
public class CommissionCalculator {

    static final String CPA_PERCENT_NOT_SUPPORTED =
            "Le modèle CPA_PERCENT n'est pas encore pris en charge : le montant de la commande est inconnu";

    public BigDecimal amountFor(CampaignInfo campaign) {
        String model = campaign.payoutModel();
        if (model == null) {
            throw new IllegalStateException("Campagne " + campaign.id() + " sans modèle de rémunération");
        }
        return switch (model) {
            case "CPC", "CPL", "CPA_FIXED" -> campaign.payoutValue();
            // payoutValue est un pourcentage : il faudrait le montant de la commande (question au formateur)
            case "CPA_PERCENT" -> throw new ConflictException(CPA_PERCENT_NOT_SUPPORTED);
            default -> throw new IllegalStateException("Modèle de rémunération inconnu : " + model);
        };
    }
}