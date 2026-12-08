package com.affiliateLink.affiliate.internal.service;

import java.net.URI;

public interface ClickService {

    /**
     * Enregistre un clic sur le lien {@code code} et renvoie l'URL de destination de l'offre,
     * complétée par {@code aff_click_id}.
     *
     * param ip adresse du visiteur : hachée immédiatement, jamais stockée ni journalisée
     * throws com.affiliateLink.common.ResourceNotFoundException lien inconnu, inactif,
     *         ou campagne qui n'est plus active (404, aucun clic enregistré)
     */
    URI registerClick(String code, String ip);
}