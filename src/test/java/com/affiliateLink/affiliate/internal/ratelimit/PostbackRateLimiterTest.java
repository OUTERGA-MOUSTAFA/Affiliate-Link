package com.affiliateLink.affiliate.internal.ratelimit;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.affiliateLink.MutableClock;
import com.affiliateLink.affiliate.internal.config.PostbackProperties;
import com.affiliateLink.affiliate.internal.metrics.AffiliateMetrics;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** Scénario 7.1 : limite de 5 déclarations par minute. */
class PostbackRateLimiterTest {

    private static final long SALMA = 3L;
    private static final long KARIM = 4L;

    private MutableClock clock;
    private PostbackRateLimiter limiter;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-13T10:00:00Z"));
        limiter = new PostbackRateLimiter(new PostbackProperties(5), clock,
                new AffiliateMetrics(new SimpleMeterRegistry()));
    }

    @Test
    void fiveDeclarationsInAMinuteAreAllowed() { // 7.1.1
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryAcquire(SALMA).allowed()).isTrue();
        }
    }

    @Test
    void theSixthIsRejectedWithTheTimeLeftInTheWindow() { // 7.1.2
        sendFive(SALMA);
        clock.advance(Duration.ofSeconds(12));

        RateLimitDecision sixth = limiter.tryAcquire(SALMA);

        assertThat(sixth.allowed()).isFalse();
        assertThat(sixth.retryAfterSeconds()).isEqualTo(48);
    }

    @Test
    void karimIsNotBlockedBySalma() { // 7.1.3
        sendFive(SALMA);
        assertThat(limiter.tryAcquire(SALMA).allowed()).isFalse();

        assertThat(limiter.tryAcquire(KARIM).allowed()).isTrue();
    }

    @Test
    void aMinuteLaterTheLimitIsAvailableAgain() { // 7.1.4
        sendFive(SALMA);
        assertThat(limiter.tryAcquire(SALMA).allowed()).isFalse();

        clock.advance(Duration.ofMinutes(1));

        assertThat(limiter.tryAcquire(SALMA).allowed()).isTrue();
    }

    @Test
    void oneMillisecondBeforeTheEndTheWindowIsStillClosed() {
        sendFive(SALMA);
        clock.advance(Duration.ofSeconds(60).minusMillis(1));

        RateLimitDecision decision = limiter.tryAcquire(SALMA);

        assertThat(decision.allowed()).isFalse();
        assertThat(decision.retryAfterSeconds()).isEqualTo(1); // jamais 0
    }

    @Test
    void rejectedDeclarationsDoNotExtendTheWindow() {
        sendFive(SALMA);
        for (int i = 0; i < 50; i++) {
            limiter.tryAcquire(SALMA); // refus en rafale
        }
        clock.advance(Duration.ofMinutes(1));

        assertThat(limiter.tryAcquire(SALMA).allowed()).isTrue();
    }

    @Test
    void fiftySimultaneousDeclarationsLetExactlyFiveThrough() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < 50; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return limiter.tryAcquire(SALMA).allowed();
                }));
            }
            start.countDown();

            long allowed = 0;
            for (Future<Boolean> result : results) {
                if (result.get(5, SECONDS)) {
                    allowed++;
                }
            }
            assertThat(allowed).isEqualTo(5); // jamais 6 : compute est atomique
        } finally {
            pool.shutdownNow();
        }
    }

    private void sendFive(long advertiserId) {
        for (int i = 0; i < 5; i++) {
            limiter.tryAcquire(advertiserId);
        }
    }
}