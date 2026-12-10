package com.affiliateLink.affiliate.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.BeanUtils;
import org.springframework.test.util.ReflectionTestUtils;

import com.affiliateLink.affiliate.internal.entity.CampaignBudget;
import com.affiliateLink.affiliate.internal.entity.Commission;
import com.affiliateLink.affiliate.internal.entity.CommissionStatus;
import com.affiliateLink.affiliate.internal.repository.CampaignBudgetRepository;
import com.affiliateLink.affiliate.internal.repository.CommissionRepository;
import com.affiliateLink.common.ConflictException;
import com.affiliateLink.offer.CampaignInfo;

@ExtendWith(MockitoExtension.class)
class CommissionRecorderTest {

    private static final long CAMPAIGN_ID = 7L;
    private static final long PARTICIPATION_ID = 1L;
    private static final UUID CLICK_ID = UUID.fromString("3f1c9a2e-7b4d-4c1a-9e2f-5d6a7b8c9d0e");
    private static final Long CONVERSION_ID = 42L;
    private static final ZoneId ZONE = ZoneId.of("Africa/Casablanca");
    private static final Instant INSTANT = Instant.parse("2026-12-10T12:00:00Z");
    private static final BigDecimal FIFTY = new BigDecimal("50.00");

    @Mock CommissionCalculator calculator;
    @Mock CampaignBudgetInitializer budgetInitializer;
    @Mock CampaignBudgetRepository campaignBudgetRepository;
    @Mock CommissionRepository commissionRepository;

    private CommissionRecorder recorder;
    private final CampaignInfo campaign = new CampaignInfo(CAMPAIGN_ID, 3L, 20L, "Crème solaire",
            LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1), new BigDecimal("1000.00"), "CPA_FIXED", FIFTY,
            "ACTIVE", "https://shop.ma/creme");

    @BeforeEach
    void setUp() {
        recorder = new CommissionRecorder(calculator, budgetInitializer, campaignBudgetRepository,
                commissionRepository, Clock.fixed(INSTANT, ZONE));
    }

    @Test
    void theAmountIsReservedAndAPendingCommissionIsCreated() {
        CampaignBudget budget = budget("1000.00", "950.00");
        when(calculator.amountFor(campaign)).thenReturn(FIFTY);
        when(campaignBudgetRepository.findByIdForUpdate(CAMPAIGN_ID)).thenReturn(Optional.of(budget));
        when(commissionRepository.save(any(Commission.class))).thenAnswer(invocation -> invocation.getArgument(0));

        recorder.create(campaign, PARTICIPATION_ID, CLICK_ID, CONVERSION_ID);

        assertThat(budget.getEngaged()).isEqualByComparingTo("1000.00");
        ArgumentCaptor<Commission> saved = ArgumentCaptor.forClass(Commission.class);
        verify(commissionRepository).save(saved.capture());
        assertThat(saved.getValue().getParticipationId()).isEqualTo(PARTICIPATION_ID);
        assertThat(saved.getValue().getClickId()).isEqualTo(CLICK_ID);
        assertThat(saved.getValue().getConversionId()).isEqualTo(CONVERSION_ID);
        assertThat(saved.getValue().getAmount()).isEqualByComparingTo(FIFTY);
        assertThat(saved.getValue().getStatus()).isEqualTo(CommissionStatus.EN_ATTENTE);
        assertThat(saved.getValue().getCreatedAt()).isEqualTo(LocalDateTime.ofInstant(INSTANT, ZONE));
    }

    @Test
    void theStepsHappenInOrderAmountLineLockThenCommission() {
        when(calculator.amountFor(campaign)).thenReturn(FIFTY);
        when(campaignBudgetRepository.findByIdForUpdate(CAMPAIGN_ID)).thenReturn(Optional.of(budget("1000.00", "0")));
        when(commissionRepository.save(any(Commission.class))).thenAnswer(invocation -> invocation.getArgument(0));

        recorder.create(campaign, PARTICIPATION_ID, CLICK_ID, null);

        InOrder order = inOrder(calculator, budgetInitializer, campaignBudgetRepository, commissionRepository);
        order.verify(calculator).amountFor(campaign);
        order.verify(budgetInitializer).ensureExists(campaign);
        order.verify(campaignBudgetRepository).findByIdForUpdate(CAMPAIGN_ID);
        order.verify(commissionRepository).save(any(Commission.class));
    }

    @Test
    void anExhaustedBudgetIsA409AndNothingIsCreated() {
        CampaignBudget budget = budget("1000.00", "960.00");
        when(calculator.amountFor(campaign)).thenReturn(FIFTY);
        when(campaignBudgetRepository.findByIdForUpdate(CAMPAIGN_ID)).thenReturn(Optional.of(budget));

        assertThatThrownBy(() -> recorder.create(campaign, PARTICIPATION_ID, CLICK_ID, CONVERSION_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessage(CommissionRecorder.BUDGET_EXHAUSTED);
        assertThat(budget.getEngaged()).isEqualByComparingTo("960.00");
        verify(commissionRepository, never()).save(any());
    }

    @Test
    void aRefusedModelLocksNothing() {
        when(calculator.amountFor(campaign)).thenThrow(new ConflictException("CPA_PERCENT"));

        assertThatThrownBy(() -> recorder.create(campaign, PARTICIPATION_ID, CLICK_ID, CONVERSION_ID))
                .isInstanceOf(ConflictException.class);
        verifyNoInteractions(budgetInitializer, campaignBudgetRepository, commissionRepository);
    }

    @Test
    void aMissingBudgetLineIsAProgrammingError() {
        when(calculator.amountFor(campaign)).thenReturn(FIFTY);
        when(campaignBudgetRepository.findByIdForUpdate(CAMPAIGN_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> recorder.create(campaign, PARTICIPATION_ID, CLICK_ID, CONVERSION_ID))
                .isInstanceOf(IllegalStateException.class);
    }

    private static CampaignBudget budget(String total, String engaged) {
        CampaignBudget budget = BeanUtils.instantiateClass(CampaignBudget.class);
        ReflectionTestUtils.setField(budget, "campaignId", CAMPAIGN_ID);
        ReflectionTestUtils.setField(budget, "total", new BigDecimal(total));
        ReflectionTestUtils.setField(budget, "engaged", new BigDecimal(engaged));
        return budget;
    }

        @Test
    void aCpcClickWithoutEnoughBudgetCreatesNothingAndThrowsNothing() {
        CampaignBudget budget = budget("1000.00", "960.00");
        when(calculator.amountFor(campaign)).thenReturn(FIFTY);
        when(campaignBudgetRepository.findByIdForUpdate(CAMPAIGN_ID)).thenReturn(Optional.of(budget));

        assertThat(recorder.createIfBudgetAllows(campaign, PARTICIPATION_ID, CLICK_ID)).isEmpty();
        assertThat(budget.getEngaged()).isEqualByComparingTo("960.00");
        verify(commissionRepository, never()).save(any());
    }

    @Test
    void aCpcClickWithEnoughBudgetCreatesACommissionWithoutConversion() {
        when(calculator.amountFor(campaign)).thenReturn(FIFTY);
        when(campaignBudgetRepository.findByIdForUpdate(CAMPAIGN_ID)).thenReturn(Optional.of(budget("1000.00", "0")));
        when(commissionRepository.save(any(Commission.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(recorder.createIfBudgetAllows(campaign, PARTICIPATION_ID, CLICK_ID))
                .hasValueSatisfying(commission -> assertThat(commission.getConversionId()).isNull());
    }
}