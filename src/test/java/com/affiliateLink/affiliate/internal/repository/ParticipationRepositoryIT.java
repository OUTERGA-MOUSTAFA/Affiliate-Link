package com.affiliateLink.affiliate.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import com.affiliateLink.PostgresTestConfiguration;
import com.affiliateLink.affiliate.internal.entity.Participation;

import jakarta.persistence.EntityManager;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestConfiguration.class)
class ParticipationRepositoryIT {

    @Autowired ParticipationRepository participationRepository;
    @Autowired EntityManager em;

    @Test
    void aSavedParticipationIsReadBackActiveAndDated() {
        Long id = participationRepository.save(new Participation(7L, 12L, "aB3dE5gH7j")).getId();
        em.flush();
        em.clear();   // oblige la relecture depuis la base, pas depuis le cache

        Participation read = participationRepository.findById(id).orElseThrow();

        assertThat(read.getCampaignId()).isEqualTo(7L);
        assertThat(read.getPublisherId()).isEqualTo(12L);
        assertThat(read.getCode()).isEqualTo("aB3dE5gH7j");
        assertThat(read.isActive()).isTrue();
        assertThat(read.getCreatedAt()).isNotNull();
    }

    @Test
    void existsByCampaignIdAndPublisherIdMatchesOnlyTheExactPair() {
        participationRepository.save(new Participation(7L, 12L, "aB3dE5gH7j"));

        assertThat(participationRepository.existsByCampaignIdAndPublisherId(7L, 12L)).isTrue();
        assertThat(participationRepository.existsByCampaignIdAndPublisherId(7L, 99L)).isFalse();
        assertThat(participationRepository.existsByCampaignIdAndPublisherId(99L, 12L)).isFalse();
    }

    @Test
    void theSamePublisherCannotJoinTheSameCampaignTwice() {
        participationRepository.saveAndFlush(new Participation(7L, 12L, "aB3dE5gH7j"));

        assertThatThrownBy(() -> participationRepository.saveAndFlush(new Participation(7L, 12L, "zY9xW7vU5t")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aDeactivatedParticipationStaysInactive() {
        Participation participation = participationRepository.save(new Participation(7L, 12L, "aB3dE5gH7j"));

        participation.deactivate();
        em.flush();
        em.clear();

        assertThat(participationRepository.findById(participation.getId()).orElseThrow().isActive()).isFalse();
    }

    @Test
    void findByCodeAndActiveTrueFindsAnActiveLink() {
        participationRepository.save(new Participation(7L, 12L, "aB3dE5gH7j"));

        assertThat(participationRepository.findByCodeAndActiveTrue("aB3dE5gH7j")).isPresent();
        assertThat(participationRepository.findByCodeAndActiveTrue("inconnu00")).isEmpty();
    }

    @Test
    void findByCodeAndActiveTrueIgnoresAnInactiveLink() {
        Participation participation = participationRepository.save(new Participation(7L, 12L, "aB3dE5gH7j"));
        participation.deactivate();
        em.flush();
        em.clear();

        assertThat(participationRepository.findByCodeAndActiveTrue("aB3dE5gH7j")).isEmpty();
    }
}
