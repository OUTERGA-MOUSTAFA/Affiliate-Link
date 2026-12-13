package com.affiliateLink.offer;

import java.util.Objects;

/**
 * US8 : publié par offer chaque fois qu'une campagne quitte ACTIVE, vers PAUSED (manuel, remplacement,
 * budget épuisé, suspension de l'advertiser) ou ENDED (archivage). affiliate s'y abonne pour désactiver
 * les participations de la campagne.
 *
 * @param campaignId campagne concernée
 * @param status     nouveau statut ("PAUSED" ou "ENDED") ; String pour ne pas exposer l'enum interne
 * @param motif      origine du changement
 */
public record CampagneMiseEnPause(Long campaignId, String status, Motif motif) {

    public CampagneMiseEnPause {
        Objects.requireNonNull(campaignId, "campaignId");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(motif, "motif");
    }

    public enum Motif { MANUEL, REMPLACEMENT, BUDGET_EPUISE, SUSPENSION_ADVERTISER }
}