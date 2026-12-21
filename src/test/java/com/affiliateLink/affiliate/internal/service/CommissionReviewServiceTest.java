package com.affiliateLink.affiliate.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.BeanUtils;
import org.springframework.test.util.ReflectionTestUtils;

import com.affiliateLink.affiliate.internal.entity.CampaignBudget;
import com.affiliateLink.affiliate.internal.entity.Commission;
import com.affiliateLink.affiliate.internal.entity.CommissionStatus;
import com.affiliateLink.affiliate.internal.entity.Participation;
import com.affiliateLink.affiliate.internal.metrics.AffiliateMetrics;
import com.affiliateLink.affiliate.internal.repository.CampaignBudgetRepository;
import com.affiliateLink.affiliate.internal.repository.CommissionRepository;
import com.affiliateLink.affiliate.internal.repository.ParticipationRepository;
import com.affiliateLink.affiliate.internal.service.impliments.CommissionReviewServiceImpl;
import com.affiliateLink.common.InvalidStatusTransitionException;
import com.affiliateLink.common.ResourceNotFoundException;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
class CommissionReviewServiceTest {

    private static final long CMD_1002 = 15L;
    private static final long PARTICIPATION_ID = 1L;
    private static final long CREME_SOLAIRE = 7L;
    private static final String COMMANDE_ANNULEE = "commande annulée";

    @Spy AffiliateMetrics metrics = new AffiliateMetrics(new SimpleMeterRegistry());
    @Mock CommissionRepository commissionRepository;
    @Mock ParticipationRepository participationRepository;
    @Mock CampaignBudgetRepository campaignBudgetRepository;
    @InjectMocks CommissionReviewServiceImpl service;

    // ---------- Scénario 5.2.4 : refuser ----------

    @Test
    void refusingCmd1002ReleasesItsAmount() {
        Commission commission = pending();
        CampaignBudget budget = budget("1000.00", "100.00");
        givenCommission(commission);
        givenBudgetOfCremeSolaire(budget);

        Commission refused = service.refuse(CMD_1002, COMMANDE_ANNULEE);

        assertThat(refused.getStatus()).isEqualTo(CommissionStatus.REFUSEE);
        assertThat(refused.getReason()).isEqualTo(COMMANDE_ANNULEE);
        assertThat(budget.getEngaged()).isEqualByComparingTo("50.00");
        assertThat(budget.remaining()).isEqualByComparingTo("950.00");
    }

    @Test
    void theCommissionIsLockedBeforeTheBudget() {
        givenCommission(pending());
        givenBudgetOfCremeSolaire(budget("1000.00", "100.00"));

        service.refuse(CMD_1002, COMMANDE_ANNULEE);

        InOrder order = inOrder(commissionRepository, campaignBudgetRepository);
        order.verify(commissionRepository).findByIdForUpdate(CMD_1002);
        order.verify(campaignBudgetRepository).findByIdForUpdate(CREME_SOLAIRE);
    }

    // ---------- Scénario 5.2.5 et refus invalides : aucun budget verrouillé ----------

    @Test
    void refusingAnAlreadyRefusedCommissionIs409AndLocksNoBudget() {
        Commission commission = pending();
        commission.refuse(COMMANDE_ANNULEE);
        givenCommission(commission);

        assertThatThrownBy(() -> service.refuse(CMD_1002, "autre motif"))
                .isInstanceOf(InvalidStatusTransitionException.class);
        verifyNoInteractions(participationRepository, campaignBudgetRepository);
    }

    @Test
    void aRefusalWithoutReasonIs400AndLocksNoBudget() {
        givenCommission(pending());

        assertThatThrownBy(() -> service.refuse(CMD_1002, "   ")).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(participationRepository, campaignBudgetRepository);
    }

    @Test
    void anUnknownCommissionIs404() {
        when(commissionRepository.findByIdForUpdate(CMD_1002)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.refuse(CMD_1002, COMMANDE_ANNULEE))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Commission introuvable");
        assertThatThrownBy(() -> service.validate(CMD_1002)).isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------- Scénario 5.1 : valider ----------

    @Test
    void validatingKeepsTheAmountEngaged() {
        givenCommission(pending());

        Commission validated = service.validate(CMD_1002);

        assertThat(validated.getStatus()).isEqualTo(CommissionStatus.VALIDEE);
        verifyNoInteractions(participationRepository, campaignBudgetRepository);
    }

    @Test
    void validatingARefusedCommissionIs409() {
        Commission commission = pending();
        commission.refuse(COMMANDE_ANNULEE);
        givenCommission(commission);

        assertThatThrownBy(() -> service.validate(CMD_1002)).isInstanceOf(InvalidStatusTransitionException.class);
    }

    // ---------- helpers ----------

    private void givenCommission(Commission commission) {
        when(commissionRepository.findByIdForUpdate(CMD_1002)).thenReturn(Optional.of(commission));
    }

    private void givenBudgetOfCremeSolaire(CampaignBudget budget) {
        when(participationRepository.findById(PARTICIPATION_ID))
                .thenReturn(Optional.of(new Participation(CREME_SOLAIRE, 12L, "aB3dE5gH7j")));
        when(campaignBudgetRepository.findByIdForUpdate(CREME_SOLAIRE)).thenReturn(Optional.of(budget));
    }

    /** Commission de 50 MAD de la vente CMD-1002 (scénario 5.2.1), EN_ATTENTE. */
    private static Commission pending() {
        Commission commission = new Commission(PARTICIPATION_ID, UUID.randomUUID(), 43L, new BigDecimal("50.00"),
                LocalDateTime.of(2026, 12, 11, 12, 0));
        ReflectionTestUtils.setField(commission, "id", CMD_1002);
        return commission;
    }

    private static CampaignBudget budget(String total, String engaged) {
        CampaignBudget budget = BeanUtils.instantiateClass(CampaignBudget.class);   // constructeur protégé
        ReflectionTestUtils.setField(budget, "campaignId", CREME_SOLAIRE);
        ReflectionTestUtils.setField(budget, "total", new BigDecimal(total));
        ReflectionTestUtils.setField(budget, "engaged", new BigDecimal(engaged));
        return budget;
    }
}