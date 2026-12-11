package com.affiliateLink.common;

/**
 * Publié par affiliate quand le budget restant d'une campagne ne couvre plus une commission.
 * Placé dans common (module OPEN) et non dans affiliate : offer l'écoute (US8) alors qu'affiliate
 * dépend déjà d'offer ; l'y mettre créerait un cycle affiliate ↔ offer.
 */
public record BudgetEpuise(Long campaignId) {
}