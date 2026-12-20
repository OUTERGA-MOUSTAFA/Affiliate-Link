package com.affiliateLink.affiliate.internal.service.impliments;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.affiliate.internal.config.AffiliateProperties;
import com.affiliateLink.affiliate.internal.dto.PostbackRequest;
import com.affiliateLink.affiliate.internal.entity.Click;
import com.affiliateLink.affiliate.internal.entity.Conversion;
import com.affiliateLink.affiliate.internal.entity.Participation;
import com.affiliateLink.affiliate.internal.repository.ClickRepository;
import com.affiliateLink.affiliate.internal.repository.ConversionRepository;
import com.affiliateLink.affiliate.internal.repository.ParticipationRepository;
import com.affiliateLink.affiliate.internal.service.PostbackResult;
import com.affiliateLink.affiliate.internal.service.PostbackService;
import com.affiliateLink.affiliate.internal.service.support.CommissionRecorder;
import com.affiliateLink.common.ConflictException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;

@Service
@Transactional
public class PostbackServiceImpl implements PostbackService {

    private static final Logger log = LoggerFactory.getLogger(PostbackServiceImpl.class);
    static final String UNIQUE_ORDER = "uk_affiliate_conversions_advertiser_order";

    private final ConversionRepository conversionRepository;
    private final ClickRepository clickRepository;
    private final ParticipationRepository participationRepository;
    private final OfferApi offerApi;
    private final CommissionRecorder commissionRecorder;
    private final Clock clock;
    private final Duration attributionWindow;

    public PostbackServiceImpl(ConversionRepository conversionRepository, ClickRepository clickRepository,
            ParticipationRepository participationRepository, OfferApi offerApi,
            CommissionRecorder commissionRecorder, Clock clock, AffiliateProperties properties) {
        Duration attributionWindow = properties.attributionWindow();
        if (attributionWindow == null || attributionWindow.isZero() || attributionWindow.isNegative()) {
            throw new IllegalStateException("affiliate.attribution-window doit être une durée positive");
        }
        this.conversionRepository = conversionRepository;
        this.clickRepository = clickRepository;
        this.participationRepository = participationRepository;
        this.offerApi = offerApi;
        this.commissionRecorder = commissionRecorder;
        this.clock = clock;
        this.attributionWindow = attributionWindow;
    }

    @Override
    public PostbackResult declare(Long advertiserId, PostbackRequest request) {
        // 1. Idempotence EN PREMIER : une déclaration renvoyée répond 200,
        //    même si le clic a depuis dépassé 30 jours ou si la campagne est en pause
        Optional<Conversion> existing =
                conversionRepository.findByAdvertiserIdAndOrderId(advertiserId, request.orderId());
        if (existing.isPresent()) {
            log.info("Postback déjà reçu : conversion {} (advertiser {})", existing.get().getId(), advertiserId);
            return PostbackResult.alreadyDeclared(existing.get());
        }

        // 2. Le clic et sa campagne : chaque refus arrête tout, rien n'est créé
        LocalDateTime now = LocalDateTime.now(clock);
        Click click = clickRepository.findById(request.clickId())
                .orElseThrow(() -> new ResourceNotFoundException("Clic introuvable"));
        CampaignInfo campaign = campaignOf(click);

        // 403 avant tout 409 : une marque n'apprend rien sur le clic d'une autre (ni son âge, ni le modèle)
        if (!advertiserId.equals(campaign.advertiserId())) {
            log.warn("Postback refusé : clic d'une autre marque (advertiser {})", advertiserId);
            throw new AccessDeniedException("Clic d'une campagne d'un autre advertiser");
        }
        if (click.getCreatedAt().isBefore(now.minus(attributionWindow))) {
            throw new ConflictException("La fenêtre d'attribution est dépassée");
        }
        if (!request.type().isPaidBy(campaign.payoutModel())) {
            throw new ConflictException("Le type " + request.type()
                    + " ne correspond pas au modèle " + campaign.payoutModel() + " de la campagne");
        }

        // 3. La conversion
        Conversion conversion;
        try {
            conversion = conversionRepository.saveAndFlush(new Conversion(request.clickId(), advertiserId,
                    request.orderId(), request.type(), now));
        } catch (DataIntegrityViolationException ex) {
            if (isConstraint(ex, UNIQUE_ORDER)) {
                // deux envois simultanés ont passé l'étape 1 : la contrainte UNIQUE tranche
                throw new ConflictException("Déclaration déjà en cours d'enregistrement : renvoyez-la");
            }
            throw ex;
        }

        // 4. La commission, dans la même transaction : budget épuisé → 409 et la conversion est annulée
        commissionRecorder.create(campaign, click.getParticipationId(), click.getId(), conversion.getId());

        log.info("Conversion {} créée (advertiser {}, type {})", conversion.getId(), advertiserId, request.type());
        return PostbackResult.created(conversion);
    }

    private static boolean isConstraint(DataIntegrityViolationException ex, String name) {
        return ex.getCause() instanceof ConstraintViolationException cve && name.equals(cve.getConstraintName());
    }

    /** Clic → participation → campagne (via l'API publique d'offer). */
    private CampaignInfo campaignOf(Click click) {
        Participation participation = participationRepository.findById(click.getParticipationId())
                .orElseThrow(() -> new ResourceNotFoundException("Clic introuvable"));
        return offerApi.getCampaign(participation.getCampaignId())
                .orElseThrow(() -> new ResourceNotFoundException("Clic introuvable"));
    }
}
