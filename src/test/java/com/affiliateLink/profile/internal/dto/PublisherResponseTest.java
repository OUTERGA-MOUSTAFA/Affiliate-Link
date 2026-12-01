package com.affiliateLink.profile.internal.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

class PublisherResponseTest {

    @Test
    void theResponseNeverExposesThePassword() {
        assertThat(Arrays.stream(PublisherResponse.class.getRecordComponents())
                .map(RecordComponent::getName))
                .doesNotContain("password");
    }
}
