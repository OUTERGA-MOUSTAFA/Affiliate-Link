package com.affiliateLink.affiliate.internal.service.impliments;

import java.net.URI;
import java.time.Clock;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import com.affiliateLink.affiliate.internal.entity.Click;
import com.affiliateLink.affiliate.internal.entity.Participation;
import com.affiliateLink.affiliate.internal.metrics.AffiliateMetrics;
import com.affiliateLink.affiliate.internal.repository.ClickRepository;
import com.affiliateLink.affiliate.internal.repository.ParticipationRepository;
import com.affiliateLink.affiliate.internal.service.ClickService;
import com.affiliateLink.affiliate.internal.service.support.BillableClickPolicy;
import com.affiliateLink.affiliate.internal.service.support.CommissionRecorder;
import com.affiliateLink.affiliate.internal.service.support.IpHasher;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;

@Service
@Transactional
public class ClickServiceImpl implements ClickService {

    private static final Logger log = LoggerFactory.getLogger(ClickServiceImpl.class);
    private static final String ACTIVE = "ACTIVE";
    static final String CLICK_ID_PARAM = "aff_click_id";

    private final ParticipationRepository participationRepository;
    private final ClickRepository clickRepository;
    private final OfferApi offerApi;
    private final IpHasher ipHasher;
    private final BillableClickPolicy billableClickPolicy;
    private final Clock clock;
    private final CommissionRecorder commissionRecorder;
    private static final String CPC = "CPC";
        private final AffiliateMetrics metrics;
    public ClickServiceImpl(ParticipationRepository participationRepository, ClickRepository clickRepository,
            OfferApi offerApi, IpHasher ipHasher, BillableClickPolicy billableClickPolicy, Clock clock,
            CommissionRecorder commissionRecorder, AffiliateMetrics metrics) {
        this.metrics = metrics;
        this.participationRepository = participationRepository;
        this.clickRepository = clickRepository;
        this.offerApi = offerApi;
        this.ipHasher = ipHasher;
        this.billableClickPolicy = billableClickPolicy;
        this.clock = clock;
        this.commissionRecorder = commissionRecorder;
    }

    @Override
    public URI registerClick(String code, String ip) {
        Participation participation = participationRepository.findByCodeAndActiveTrue(code)
                .orElseThrow(ClickServiceImpl::linkNotFound);

        CampaignInfo campaign = offerApi.getCampaign(participation.getCampaignId())
                .filter(c -> ACTIVE.equals(c.status()))
                .orElseThrow(ClickServiceImpl::linkNotFound);

        String ipHash = ipHasher.hash(ip);
        LocalDateTime now = LocalDateTime.now(clock);
        boolean billable = billableClickPolicy.isBillable(participation.getId(), ipHash, now);

        Click click = clickRepository.save(new Click(participation.getId(), ipHash, billable, now));
        metrics.clic(billable);

        // CPC : un clic facturable est payé. Budget insuffisant : pas de commission,
        // mais le visiteur est redirigé
        if (billable && CPC.equals(campaign.payoutModel())
                && commissionRecorder.createIfBudgetAllows(campaign, participation.getId(), click.getId()).isEmpty()) {
            // log.info("Clic {} facturable sans commission : budget épuisé (campagne {})", click.getId(), campaign.id());
            log.atInfo()
                    .setMessage("Clic facturable sans commission : budget épuisé (campagne {})")
                    .addArgument(campaign.id())
                    .addKeyValue("event", "clic.sans_commission")
                    .addKeyValue("raison", "BUDGET_EPUISE")
                    .addKeyValue("campaignId", campaign.id())
                    .log();
        }

        // log.debug("Clic {} sur la participation {} (facturable={})", click.getId(), participation.getId(), billable);
        log.atDebug()
                .setMessage("Clic sur la participation {} (facturable={})")
                .addArgument(participation.getId())
                .addArgument(billable)
                .addKeyValue("event", "clic.enregistre")
                .addKeyValue("participationId", participation.getId())
                .addKeyValue("campaignId", campaign.id())
                .addKeyValue("facturable", billable)
                .log();
        return UriComponentsBuilder.fromUriString(campaign.landingUrl())
                .queryParam(CLICK_ID_PARAM, click.getId())
                .build()
                .toUri();
    }

    /**
     * Même réponse pour un code inconnu, un lien désactivé ou une campagne arrêtée.
     */
    private static ResourceNotFoundException linkNotFound() {
        return new ResourceNotFoundException("Lien introuvable");
    }
}