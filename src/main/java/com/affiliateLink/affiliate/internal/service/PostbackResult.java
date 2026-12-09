package com.affiliateLink.affiliate.internal.service;

import com.affiliateLink.affiliate.internal.entity.Conversion;

/** Résultat d'un postback : la conversion, et si elle vient d'être créée (201) ou existait déjà (200). */
public record PostbackResult(Conversion conversion, boolean created) {

    public static PostbackResult created(Conversion conversion) {
        return new PostbackResult(conversion, true);
    }

    public static PostbackResult alreadyDeclared(Conversion conversion) {
        return new PostbackResult(conversion, false);
    }
}