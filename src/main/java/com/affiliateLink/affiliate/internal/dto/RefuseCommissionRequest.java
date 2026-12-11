package com.affiliateLink.affiliate.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Motif du refus, obligatoire (scénario 5.2.4 : « commande annulée »). */
public record RefuseCommissionRequest(
        @NotBlank @Size(max = 255) String reason) {   // reason VARCHAR(255) dans V16
}