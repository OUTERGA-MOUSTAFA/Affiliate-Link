package com.affiliateLink.affiliate.internal.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.affiliateLink.MutableClock;
import com.affiliateLink.affiliate.internal.config.PostbackProperties;
import com.affiliateLink.affiliate.internal.metrics.AffiliateMetrics;
import com.affiliateLink.common.RateLimitExceededException;
import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.Role;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class PostbackRateLimitInterceptorTest {

    private MutableClock clock;
    private PostbackRateLimitInterceptor interceptor;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-13T10:00:00Z"));
        interceptor = new PostbackRateLimitInterceptor(new PostbackRateLimiter(new PostbackProperties(5), clock,
                new AffiliateMetrics(new SimpleMeterRegistry())));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void anAdvertiserWithinTheLimitGoesThrough() throws Exception {
        loggedInAs(3L, Role.ADVERTISER);

        for (int i = 0; i < 5; i++) {
            assertThat(preHandle()).isTrue();
        }
    }

    @Test
    void theSixthDeclarationIsStoppedWithRetryAfter() throws Exception {
        loggedInAs(3L, Role.ADVERTISER);
        for (int i = 0; i < 5; i++) {
            preHandle();
        }

        assertThatThrownBy(this::preHandle)
                .isInstanceOf(RateLimitExceededException.class)
                .extracting(e -> ((RateLimitExceededException) e).getRetryAfterSeconds())
                .isEqualTo(60L);
    }

    @Test
    void aPublisherIsNotCountedSoThatPreAuthorizeAnswers403() throws Exception {
        loggedInAs(12L, Role.PUBLISHER);

        for (int i = 0; i < 20; i++) {
            assertThat(preHandle()).isTrue();
        }
    }

    @Test
    void withoutAuthenticationNothingIsCounted() throws Exception {
        assertThat(preHandle()).isTrue();
    }

    // ---------- helpers ----------

    private boolean preHandle() throws Exception {
        return interceptor.preHandle(new MockHttpServletRequest("POST", "/api/postbacks"),
                new MockHttpServletResponse(), new Object());
    }

    private static void loggedInAs(long id, Role role) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new CurrentProfile(id, role), null, List.of()));
    }
}