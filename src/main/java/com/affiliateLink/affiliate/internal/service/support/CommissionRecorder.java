package com.affiliateLink.affiliate.internal.service.support;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.affiliate.internal.entity.CampaignBudget;
import com.affiliateLink.affiliate.internal.entity.Commission;
import com.affiliateLink.affiliate.internal.metrics.AffiliateMetrics;
import com.affiliateLink.affiliate.internal.repository.CampaignBudgetRepository;
import com.affiliateLink.affiliate.internal.repository.CommissionRepository;
import com.affiliateLink.common.BudgetEpuise;
import com.affiliateLink.common.ConflictException;
import com.affiliateLink.offer.CampaignInfo;

/**
 * Réserve le montant d'une commission dans le budget de la campagne, sous
 * verrou, et crée la commission.
 * Tout se passe dans la transaction de l'appelant (clic CPC ou postback) : un
 * refus annule tout.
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
    private final ApplicationEventPublisher eventPublisher;
    private final AffiliateMetrics metrics;

    public CommissionRecorder(CommissionCalculator calculator, CampaignBudgetInitializer budgetInitializer,
            CampaignBudgetRepository campaignBudgetRepository, CommissionRepository commissionRepository,
            Clock clock, ApplicationEventPublisher eventPublisher, AffiliateMetrics metrics) {
        this.metrics = metrics;
        this.calculator = calculator;
        this.budgetInitializer = budgetInitializer;
        this.campaignBudgetRepository = campaignBudgetRepository;
        this.commissionRepository = commissionRepository;
        this.clock = clock;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Postback (CPL, CPA) : crée la commission ou refuse.
     *
     * @param conversionId la conversion qui vient d'être créée
     * @throws ConflictException budget insuffisant (409 « Budget épuisé ») : toute
     *                           la transaction est annulée,
     *                           conversion comprise
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Commission create(CampaignInfo campaign, Long participationId, UUID clickId, Long conversionId) {
        return reserve(campaign, participationId, clickId, conversionId)
                .orElseThrow(() -> new ConflictException(BUDGET_EXHAUSTED));
    }

    /**
     * Clic facturable (CPC) : crée la commission si le budget le permet, sinon
     * rien.
     * Aucune exception pour un budget insuffisant : la transaction du clic reste
     * valide et le visiteur
     * est redirigé (une exception traversant ce proxy marquerait la transaction
     * rollback-only).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Commission> createIfBudgetAllows(CampaignInfo campaign, Long participationId, UUID clickId) {
        return reserve(campaign, participationId, clickId, null);
    }

    /**
     * Montant, initialisation, verrou, vérification, réservation et commission.
     * Vide si le budget est insuffisant.
     */
    private Optional<Commission> reserve(CampaignInfo campaign, Long participationId, UUID clickId,
            Long conversionId) {
        // 1. Le montant d'abord : un refus (CPA_PERCENT) ne doit verrouiller aucun
        // budget
        BigDecimal amount = calculator.amountFor(campaign);

        // 2. La ligne existe (première commission de la campagne)
        budgetInitializer.ensureExists(campaign);

        // 3. Verrou : une seule réservation à la fois par campagne, jusqu'au COMMIT
        CampaignBudget budget = campaignBudgetRepository.findByIdForUpdate(campaign.id())
                .orElseThrow(() -> new IllegalStateException("Budget absent pour la campagne " + campaign.id()));

        // 4. Vérifier puis réserver
        if (!budget.canEngage(amount)) {
            // log.info("Commission refusée : budget épuisé pour la campagne {}", campaign.id());
            log.atInfo()
                    .setMessage("Commission refusée : budget épuisé pour la campagne {}")
                    .addArgument(campaign.id())
                    .addKeyValue("event", "commission.refusee")
                    .addKeyValue("raison", "BUDGET_EPUISE")
                    .addKeyValue("campaignId", campaign.id())
                    .log();
            return Optional.empty();
        }
        budget.engage(amount); // UPDATE au COMMIT (entité gérée)

        // 5. La commission, dans la même transaction
        Commission commission = commissionRepository.save(
                new Commission(participationId, clickId, conversionId, amount, LocalDateTime.now(clock)));
        // log.info("Commission {} de {} réservée sur la campagne {} (restant {})",
        //         commission.getId(), amount, campaign.id(), budget.remaining());
        log.atInfo()
                .setMessage("Commission {} de {} réservée sur la campagne {} (restant {})")
                .addArgument(commission.getId())
                .addArgument(amount)
                .addArgument(campaign.id())
                .addArgument(budget.remaining())
                .addKeyValue("event", "commission.reservee")
                .addKeyValue("commissionId", commission.getId())
                .addKeyValue("modele", campaign.payoutModel())
                .addKeyValue("montant", amount)
                .addKeyValue("campaignId", campaign.id())
                .addKeyValue("budgetRestant", budget.remaining())
                .log();

        // 6. Ce qui reste ne paie plus une commission : on le signale (offer met la
        // campagne en pause, US8).
        // Publié dans la transaction : annulé avec elle, délivré aux listeners après le
        // COMMIT
        if (budget.remaining().compareTo(amount) < 0) {
            // log.info("Budget épuisé pour la campagne {} (restant {})", campaign.id(), budget.remaining());
            log.atInfo()
                    .setMessage("Budget épuisé pour la campagne {} (restant {})")
                    .addArgument(campaign.id())
                    .addArgument(budget.remaining())
                    .addKeyValue("event", "budget.epuise")
                    .addKeyValue("campaignId", campaign.id())
                    .addKeyValue("budgetRestant", budget.remaining())
                    .log();
            eventPublisher.publishEvent(new BudgetEpuise(campaign.id()));
        }

        
        metrics.commission(campaign.payoutModel());
        return Optional.of(commission);
    }
}