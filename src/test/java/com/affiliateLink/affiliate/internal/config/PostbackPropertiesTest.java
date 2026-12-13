package com.affiliateLink.affiliate.internal.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class PostbackPropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(PostbackConfig.class);

    @Test
    void theLimitIsReadFromAffiliatePostbackRateLimitPerMinute() {
        runner.withPropertyValues("affiliate.postback.rate-limit-per-minute=5")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(PostbackProperties.class).rateLimitPerMinute()).isEqualTo(5);
                });
    }

    @Test
    void theEnvironmentVariableSpellingIsAcceptedToo() {
        runner.withPropertyValues("AFFILIATE_POSTBACK_RATELIMITPERMINUTE=600")
                .run(context -> assertThat(context.getBean(PostbackProperties.class).rateLimitPerMinute())
                        .isEqualTo(600));
    }

    @Test
    void aMissingLimitPreventsTheApplicationFromStarting() {
        runner.run(context -> assertThat(context).hasFailed());   // 0 < @Min(1)
    }

    @ParameterizedTest
    @ValueSource(strings = { "0", "-1", "100001", "beaucoup" })
    void anAbsurdLimitPreventsTheApplicationFromStarting(String value) {
        runner.withPropertyValues("affiliate.postback.rate-limit-per-minute=" + value)
                .run(context -> assertThat(context).hasFailed());
    }
}