package com.affiliateLink.affiliate.internal.service;

import com.affiliateLink.affiliate.internal.dto.PostbackRequest;

public interface PostbackService {

    /**
     * Enregistre la conversion déclarée par l'advertiser du token.
     * Une commande déjà déclarée par cette marque est renvoyée telle quelle, sans rien créer (200).
     *
     * param advertiserId identifiant lu depuis le token, jamais depuis le corps
     */
    PostbackResult declare(Long advertiserId, PostbackRequest request);
}