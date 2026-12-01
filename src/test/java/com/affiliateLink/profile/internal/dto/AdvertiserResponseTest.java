package com.affiliateLink.profile.internal.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

class AdvertiserResponseTest {

    @Test
    void theResponseNeverExposesThePassword() {
        assertThat(Arrays.stream(AdvertiserResponse.class.getRecordComponents())
                .map(RecordComponent::getName))
                .doesNotContain("password");
    }
}