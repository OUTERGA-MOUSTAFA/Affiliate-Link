package com.affiliateLink.affiliate.internal.service.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.affiliateLink.affiliate.internal.service.support.AffiliateCodeGenerator;

class AffiliateCodeGeneratorTest {

    private final AffiliateCodeGenerator generator = new AffiliateCodeGenerator();

    @Test
    void aCodeHasTenBase62Characters() {
        assertThat(generator.next()).hasSize(10).matches("[0-9A-Za-z]{10}");
    }

    @Test
    void tenThousandCodesAreAllDifferent() {
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < 10_000; i++) {
            codes.add(generator.next());
        }
        assertThat(codes).hasSize(10_000);
    }
}