package com.affiliateLink.affiliate.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import com.affiliateLink.PostgresTestConfiguration;
import com.affiliateLink.affiliate.internal.entity.CampaignBudget;

import jakarta.persistence.EntityManager;
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestConfiguration.class)
public class CampaignBudgetRepositoryIT {

    @Autowired
    CampaignBudgetRepository campaignBudgetRepository;
    @Autowired
    EntityManager em;

    @Test
    void theFirstCallCreatesTheLineWithNothingEngaged() {
        int created = campaignBudgetRepository.insertIfAbsent(7L, new BigDecimal("1000.00"));
        em.clear();// vidé memoir Hibernate

        CampaignBudget budget = campaignBudgetRepository.findById(7L).orElseThrow();
        assertThat(created).isEqualTo(1);
        assertThat(budget.getTotal()).isEqualByComparingTo("1000.00");
        assertThat(budget.getEngaged()).isEqualByComparingTo("0");
        assertThat(budget.remaining()).isEqualByComparingTo("1000.00");
    }

    @Test
    void aSecondCallDoesNothingAndKeepsTheFirstTotal() {
        campaignBudgetRepository.insertIfAbsent(7L, new BigDecimal("1000.00"));

        int created = campaignBudgetRepository.insertIfAbsent(7L, new BigDecimal("500.00"));
        em.clear();

        assertThat(created).isZero();
        assertThat(campaignBudgetRepository.findById(7L).orElseThrow().getTotal()).isEqualByComparingTo("1000.00");
        assertThat(campaignBudgetRepository.count()).isEqualTo(1);
    }

    @Test
    void eachCampaignHasItsOwnLine() {
        campaignBudgetRepository.insertIfAbsent(7L, new BigDecimal("1000.00"));
        campaignBudgetRepository.insertIfAbsent(8L, new BigDecimal("300.00"));

        assertThat(campaignBudgetRepository.count()).isEqualTo(2);
    }
}
