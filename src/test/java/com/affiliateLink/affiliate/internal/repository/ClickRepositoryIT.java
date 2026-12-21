package com.affiliateLink.affiliate.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import com.affiliateLink.PostgresTestConfiguration;
import com.affiliateLink.affiliate.internal.entity.Click;
import com.affiliateLink.affiliate.internal.entity.Participation;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestConfiguration.class)
class ClickRepositoryIT {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 12, 0);
    private static final String HASH = "a".repeat(64);
    private static final String OTHER_HASH = "b".repeat(64);

    @Autowired ParticipationRepository participationRepository;
    @Autowired ClickRepository clickRepository;

    private Long participationId;

    @BeforeEach
    void givenAParticipation() {
        participationId = participationRepository.save(new Participation(7L, 12L, "aB3dE5gH7j")).getId();
    }

    @Test
    void aSavedClickGetsAGeneratedUuid() {
        Click saved = clickRepository.saveAndFlush(new Click(participationId, HASH, true, NOW));

        assertThat(saved.getId()).isNotNull();
    }

    @Test
    void aBillableClick2MinutesAgoIsFound() {
        click(participationId, HASH, true, 2);

        assertThat(billableSince10Minutes(participationId, HASH)).isTrue();
    }

    @Test
    void aBillableClick15MinutesAgoIsNotFound() {
        click(participationId, HASH, true, 15);

        assertThat(billableSince10Minutes(participationId, HASH)).isFalse();
    }

    @Test
    void aNonBillableClickIsIgnored() {
        click(participationId, HASH, false, 2);

        assertThat(billableSince10Minutes(participationId, HASH)).isFalse();
    }

    @Test
    void anotherVisitorIsIgnored() {
        click(participationId, OTHER_HASH, true, 2);

        assertThat(billableSince10Minutes(participationId, HASH)).isFalse();
    }

    @Test
    void anotherLinkIsIgnored() {
        Long otherParticipation = participationRepository.save(new Participation(8L, 12L, "zY9xW7vU5t")).getId();
        click(otherParticipation, HASH, true, 2);

        assertThat(billableSince10Minutes(participationId, HASH)).isFalse();
    }

    private void click(Long participation, String ipHash, boolean billable, int minutesAgo) {
        clickRepository.save(new Click(participation, ipHash, billable, NOW.minusMinutes(minutesAgo)));
        // metrics.clic(billable);

    }

    private boolean billableSince10Minutes(Long participation, String ipHash) {
        return clickRepository.existsByParticipationIdAndIpHashAndBillableTrueAndCreatedAtAfter(
                participation, ipHash, NOW.minusMinutes(10));
    }
}