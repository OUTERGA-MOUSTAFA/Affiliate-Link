package com.affiliateLink.affiliate.internal.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ConversionTypeTest {

    @ParameterizedTest(name = "{0} sur {1} : payé = {2}")
    @CsvSource({
            "LEAD, CPL,         true",
            "SALE, CPL,         false",
            "SALE, CPA_FIXED,   true",
            "LEAD, CPA_FIXED,   false",
            "SALE, CPA_PERCENT, true",
            "LEAD, CPA_PERCENT, false",
            "LEAD, CPC,         false",
            "SALE, CPC,         false",
            "SALE, CPI,         false",   // modèle inconnu : refusé
    })
    void eachModelPaysOnlyItsOwnResult(ConversionType type, String payoutModel, boolean paid) {
        assertThat(type.isPaidBy(payoutModel)).isEqualTo(paid);
    }

    @ParameterizedTest
    @CsvSource({ "LEAD", "SALE" })
    void aMissingModelPaysNothing(ConversionType type) {
        assertThat(type.isPaidBy(null)).isFalse();
    }
}
