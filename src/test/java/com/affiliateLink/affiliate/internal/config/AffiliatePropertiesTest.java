package com.affiliateLink.affiliate.internal.config;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

public class AffiliatePropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(AffiliateConfig.class)
            .withPropertyValues("affiliate.ip-secret=dGVzdC1zZWNyZXQtZGUtMzItb2N0ZXRzLW1pbmltdW0hIQ==",
                    "affiliate.postback.rate-limit-per-minute=5");

    @Test
    void theDurationsAreReadInTheirHumanFormat() {
        runner.withPropertyValues("affiliate.billable-click-window=10m", "affiliate.attribution-window=30d")
                .run(context -> {
                    AffiliateProperties properties = context.getBean(AffiliateProperties.class);
                    assertThat(properties.billableClickWindow()).isEqualTo(Duration.ofMinutes(10));
                    assertThat(properties.attributionWindow()).isEqualTo(Duration.ofDays(30));
                });
    }

    @Test
    void aMissingWindowPreventsTheApplicationFromStarting() {
        runner.withPropertyValues("affiliate.attribution-window=30d")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void anAttributionWindowShorterThanADayIsRefused() {
        runner.withPropertyValues("affiliate.billable-click-window=10m", "affiliate.attribution-window=12h")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void theSecretNeverAppearsInToString() {
        assertThat(new AffiliateProperties("tres-secret", Duration.ofMinutes(10), Duration.ofDays(30)).toString())
                .doesNotContain("tres-secret");
    }
}