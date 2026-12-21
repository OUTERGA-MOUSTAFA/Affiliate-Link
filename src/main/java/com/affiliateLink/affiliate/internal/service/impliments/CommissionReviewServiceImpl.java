package com.affiliateLink.affiliate.internal.service.impliments;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.affiliate.internal.entity.CampaignBudget;
import com.affiliateLink.affiliate.internal.entity.Commission;
import com.affiliateLink.affiliate.internal.entity.Participation;
import com.affiliateLink.affiliate.internal.metrics.AffiliateMetrics;
import com.affiliateLink.affiliate.internal.metrics.AffiliateMetrics.Decision;
import com.affiliateLink.affiliate.internal.repository.CampaignBudgetRepository;
import com.affiliateLink.affiliate.internal.repository.CommissionRepository;
import com.affiliateLink.affiliate.internal.repository.ParticipationRepository;
import com.affiliateLink.affiliate.internal.service.CommissionReviewService;
import com.affiliateLink.common.ResourceNotFoundException;

@Service
@Transactional
public class CommissionReviewServiceImpl implements CommissionReviewService {

    private static final Logger log = LoggerFactory.getLogger(CommissionReviewServiceImpl.class);

    private final CommissionRepository commissionRepository;
    private final ParticipationRepository participationRepository;
    private final CampaignBudgetRepository campaignBudgetRepository;
    private  final AffiliateMetrics metrics;
    public CommissionReviewServiceImpl(CommissionRepository commissionRepository,
            ParticipationRepository participationRepository, CampaignBudgetRepository campaignBudgetRepository, AffiliateMetrics metrics) {
        this.metrics = metrics;
        this.commissionRepository = commissionRepository;
        this.participationRepository = participationRepository;
        this.campaignBudgetRepository = campaignBudgetRepository;
    }

    @Override
    public Commission validate(Long commissionId) {
        Commission commission = lockedCommission(commissionId);
        commission.validate();   // 409 si déjà validée ou refusée ; UPDATE au COMMIT
        // log.info("Commission {} validée", commissionId);
        log.atInfo()
                .setMessage("Commission {} validée")
                .addArgument(commissionId)
                .addKeyValue("event", "commission.validee")
                .addKeyValue("decision", "validee")
                .addKeyValue("commissionId", commissionId)
                .log();
        metrics.decision(Decision.VALIDEE);
        return commission;
    }

    @Override
    public Commission refuse(Long commissionId, String reason) {
        // 1. Verrou sur la commission : deux refus simultanés ne libèrent pas deux fois
        Commission commission = lockedCommission(commissionId);

        // 2. La transition d'abord : déjà validée ou refusée → 409, sans verrouiller le budget
        commission.refuse(reason);

        // 3. Le même verrou que la réservation (US4) : une libération et une réservation ne se croisent pas
        Long campaignId = campaignIdOf(commission);
        CampaignBudget budget = campaignBudgetRepository.findByIdForUpdate(campaignId)
                .orElseThrow(() -> new IllegalStateException("Budget absent pour la campagne " + campaignId));
        budget.release(commission.getAmount());   // UPDATE au COMMIT

        // log.info("Commission {} refusée : {} rendus à la campagne {} (restant {})",
        //         commissionId, commission.getAmount(), campaignId, budget.remaining());
        log.atInfo()
                .setMessage("Commission {} refusée : {} rendus à la campagne {} (restant {})")
                .addArgument(commissionId)
                .addArgument(commission.getAmount())
                .addArgument(campaignId)
                .addArgument(budget.remaining())
                .addKeyValue("event", "commission.refusee")
                .addKeyValue("decision", "refusee")
                .addKeyValue("commissionId", commissionId)
                .addKeyValue("campaignId", campaignId)
                .addKeyValue("montant", commission.getAmount())
                .addKeyValue("budgetRestant", budget.remaining())
                .log();
        metrics.decision(Decision.REFUSEE); 
        return commission;
    }

    private Commission lockedCommission(Long commissionId) {
        return commissionRepository.findByIdForUpdate(commissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Commission introuvable"));
    }

    private Long campaignIdOf(Commission commission) {
        return participationRepository.findById(commission.getParticipationId())
                .map(Participation::getCampaignId)
                .orElseThrow(() -> new IllegalStateException(
                        "Participation absente pour la commission " + commission.getId()));
    }
}