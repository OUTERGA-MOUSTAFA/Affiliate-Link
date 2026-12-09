package com.affiliateLink.affiliate.internal.dto;

import java.util.UUID;

import com.affiliateLink.affiliate.internal.entity.ConversionType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Déclaration d'une conversion par la marque (postback).
 * Aucun advertiserId ici : l'advertiser est toujours lu depuis le token (protection BOLA/IDOR).
 */
public record PostbackRequest(
        @NotNull UUID clickId,                        // l'affi_click_id reçu lors de la redirection
        @NotBlank @Size(max = 100) String orderId,    // numéro de commande de la marque (VARCHAR(100) en base)
        @NotNull ConversionType type) {

    public PostbackRequest {
        // " CMD-1001 " et "CMD-1001" sont la même commande : sinon l'idempotence serait contournée
        orderId = (orderId == null) ? null : orderId.strip();
    }
}