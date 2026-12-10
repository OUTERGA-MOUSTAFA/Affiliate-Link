package com.affiliateLink.affiliate.internal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.affiliate.internal.entity.CampaignBudget;
import com.affiliateLink.affiliate.internal.entity.Commission;
import com.affiliateLink.affiliate.internal.repository.CampaignBudgetRepository;
import com.affiliateLink.affiliate.internal.repository.CommissionRepository;
import com.affiliateLink.common.ConflictException;
import com.affiliateLink.offer.CampaignInfo;

/**
 * Réserve le montant d'une commission dans le budget de la campagne, sous verrou, et crée la commission.
 * Tout se passe dans la transaction de l'appelant (clic CPC ou postback) : un refus annule tout.
 */
@Component
public class CommissionRecorder {

    private static final Logger log = LoggerFactory.getLogger(CommissionRecorder.class);
    static final String BUDGET_EXHAUSTED = "Budget épuisé";

    private final CommissionCalculator calculator;
    private final CampaignBudgetInitializer budgetInitializer;
    private final CampaignBudgetRepository campaignBudgetRepository;
    private final CommissionRepository commissionRepository;
    private final Clock clock;

    public CommissionRecorder(CommissionCalculator calculator, CampaignBudgetInitializer budgetInitializer,
            CampaignBudgetRepository campaignBudgetRepository, CommissionRepository commissionRepository,
            Clock clock) {
        this.calculator = calculator;
        this.budgetInitializer = budgetInitializer;
        this.campaignBudgetRepository = campaignBudgetRepository;
        this.commissionRepository = commissionRepository;
        this.clock = clock;
    }

    /**
     * param conversionId null en CPC
     * throws ConflictException budget insuffisant (409 « Budget épuisé ») ou CPA_PERCENT
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Commission record(CampaignInfo campaign, Long participationId, UUID clickId, Long conversionId) {
        // 1. Le montant d'abord : un refus (CPA_PERCENT) ne doit verrouiller aucun budget
        BigDecimal amount = calculator.amountFor(campaign);

        // 2. La ligne existe (première commission de la campagne)
        budgetInitializer.ensureExists(campaign);

        // 3. Verrou : une seule réservation à la fois par campagne, jusqu'au COMMIT
        CampaignBudget budget = campaignBudgetRepository.findByIdForUpdate(campaign.id())
                .orElseThrow(() -> new IllegalStateException("Budget absent pour la campagne " + campaign.id()));

        // 4. Vérifier puis réserver
        if (!budget.canEngage(amount)) {
            log.info("Commission refusée : budget épuisé pour la campagne {}", campaign.id());
            throw new ConflictException(BUDGET_EXHAUSTED);
        }
        budget.engage(amount);   // UPDATE au COMMIT (entité gérée)

        // 5. La commission, dans la même transaction
        Commission commission = commissionRepository.save(
                new Commission(participationId, clickId, conversionId, amount, LocalDateTime.now(clock)));
        log.info("Commission {} de {} réservée sur la campagne {} (restant {})",
                commission.getId(), amount, campaign.id(), budget.remaining());
        return commission;
    }
}