package com.affiliateLink.affiliate.internal.service.support;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.affiliateLink.affiliate.internal.repository.CampaignBudgetRepository;
import com.affiliateLink.affiliate.internal.service.support.CampaignBudgetInitializer;
import com.affiliateLink.offer.CampaignInfo;

@ExtendWith(MockitoExtension.class)
class CampaignBudgetInitializerTest {

    @Mock
    CampaignBudgetRepository campaignBudgetRepository;
    @InjectMocks
    CampaignBudgetInitializer initializer;

    @Test
    void theLineIsCreatedFromTheBudgetOfTheCampaign() {
        initializer.ensureExists(campaign(7L, "1000.00"));

        verify(campaignBudgetRepository).insertIfAbsent(7L, new BigDecimal("1000.00"));
    }

    @Test
    void anExistingLineIsNotAnError() {
        when(campaignBudgetRepository.insertIfAbsent(7L, new BigDecimal("1000.00"))).thenReturn(0);

        assertThatCode(() -> initializer.ensureExists(campaign(7L, "1000.00"))).doesNotThrowAnyException();
    }

    private static CampaignInfo campaign(long id, String budget) {
        return new CampaignInfo(id, 3L, 1L, "Crème solaire", LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1),
                new BigDecimal(budget), "CPA_FIXED", new BigDecimal("50.00"), "ACTIVE", "https://shop.ma/creme");
    }
}