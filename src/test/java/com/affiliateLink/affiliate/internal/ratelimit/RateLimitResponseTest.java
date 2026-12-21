package com.affiliateLink.affiliate.internal.ratelimit;

import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;

import com.affiliateLink.MutableClock;
import com.affiliateLink.affiliate.internal.config.PostbackProperties;
import com.affiliateLink.affiliate.internal.metrics.AffiliateMetrics;
import com.affiliateLink.common.GlobalExceptionHandler;
import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.Role;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * De l'intercepteur à la réponse HTTP : la 6e déclaration de la minute reçoit
 * 429 + Retry-After et n'est pas traitée.
 */
class RateLimitResponseTest {

    private final AtomicInteger treated = new AtomicInteger();
    private MutableClock clock;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-13T10:00:00Z"));
        PostbackRateLimitInterceptor interceptor = new PostbackRateLimitInterceptor(new PostbackRateLimiter(
                new PostbackProperties(5), clock, new AffiliateMetrics(new SimpleMeterRegistry())));
        mockMvc = MockMvcBuilders.standaloneSetup(new FakePostbackController(treated))
                .addMappedInterceptors(new String[] { "/api/postbacks/**" }, interceptor)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new CurrentProfile(3L, Role.ADVERTISER), null, List.of()));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void theSixthDeclarationOfTheMinuteIs429WithRetryAfterAndIsNotTreated() throws Exception {
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/postbacks")).andExpect(status().isOk());
        }
        clock.advance(Duration.ofSeconds(12));

        mockMvc.perform(post("/api/postbacks"))
                .andExpect(problem(HttpStatus.TOO_MANY_REQUESTS))
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "48"));

        assertThat(treated).hasValue(5); // « La déclaration n'est pas traitée » (7.1.2)
    }

    @Test
    void aMinuteLaterTheDeclarationIsTreatedAgain() throws Exception {
        for (int i = 0; i < 6; i++) {
            mockMvc.perform(post("/api/postbacks"));
        }
        clock.advance(Duration.ofMinutes(1));

        mockMvc.perform(post("/api/postbacks")).andExpect(status().isOk());
        assertThat(treated).hasValue(6);
    }

    /**
     * Remplace PostbackController : compte seulement les déclarations qui
     * l'atteignent.
     */
    @RestController
    static class FakePostbackController {
        private final AtomicInteger treated;

        FakePostbackController(AtomicInteger treated) {
            this.treated = treated;
        }

        @PostMapping("/api/postbacks")
        void declare() {
            treated.incrementAndGet();
        }
    }
}