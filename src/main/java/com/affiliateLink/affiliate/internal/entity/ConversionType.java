package com.affiliateLink.affiliate.internal.entity;

public enum ConversionType {
    LEAD, SALE;

    //  Ce résultat est-il rémunéré par ce modèle de campagne ?
    //  CPL paie les inscriptions, CPA (fixe ou pourcentage) les ventes, CPC uniquement les clics.
         public boolean isPaidBy(String payoutModel) {
        if (payoutModel == null) {
            return false;
        }
        return switch (payoutModel) {
            case "CPL" -> this == LEAD;
            case "CPA_FIXED", "CPA_PERCENT" -> this == SALE;
            default -> false;   // CPC : seul le clic est payé ; modèle inconnu : refusé par prudence
        };
    }
}