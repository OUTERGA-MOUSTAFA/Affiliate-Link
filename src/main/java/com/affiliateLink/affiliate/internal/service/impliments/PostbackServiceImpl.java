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
import com.affiliateLink.affiliate.internal.metrics.AffiliateMetrics;
import com.affiliateLink.affiliate.internal.metrics.AffiliateMetrics.Raison;
import com.affiliateLink.affiliate.internal.metrics.AffiliateMetrics.Resultat;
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

import io.micrometer.core.instrument.Timer;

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
    private final AffiliateMetrics metrics;
    
    public PostbackServiceImpl(ConversionRepository conversionRepository, ClickRepository clickRepository,
            ParticipationRepository participationRepository, OfferApi offerApi,
            CommissionRecorder commissionRecorder, Clock clock, AffiliateProperties properties,
            AffiliateMetrics metrics) {
        this.metrics = metrics;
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
        Timer.Sample sample = metrics.debutPostback();
        // 1. Idempotence EN PREMIER : une déclaration renvoyée répond 200,
        // même si le clic a depuis dépassé 30 jours ou si la campagne est en pause
        Optional<Conversion> existing = conversionRepository.findByAdvertiserIdAndOrderId(advertiserId,
                request.orderId());

        

        if (existing.isPresent()) {
            // log.info("Postback déjà reçu : conversion {} (advertiser {})",
            // existing.get().getId(), advertiserId);
            log.atInfo() // un doublon est normal (idempotence) : INFO, pas WARN
                    .setMessage("Postback déjà reçu : conversion {} (advertiser {})")
                    .addArgument(existing.get().getId())
                    .addArgument(advertiserId)
                    .addKeyValue("event", "postback.doublon")
                    .addKeyValue("resultat", "doublon")
                    .addKeyValue("conversionId", existing.get().getId())
                    .addKeyValue("advertiserId", advertiserId)
                    .log();
            metrics.postback(sample, Resultat.DOUBLON, Raison.AUCUNE);
            return PostbackResult.alreadyDeclared(existing.get());
        }

        // 2. Le clic et sa campagne : chaque refus arrête tout, rien n'est créé
        LocalDateTime now = LocalDateTime.now(clock);
        // Click click = clickRepository.findById(request.clickId())
        // .orElseThrow(() -> new ResourceNotFoundException("Clic introuvable"));
        Click click = clickRepository.findById(request.clickId())
                .orElseThrow(() -> refuse(sample, Raison.CLIC_INCONNU, advertiserId,
                        new ResourceNotFoundException("Clic introuvable")));
        CampaignInfo campaign = campaignOf(click) // renvoie maintenant un Optional
                .orElseThrow(() -> refuse(sample, Raison.CLIC_INCONNU, advertiserId,
                        new ResourceNotFoundException("Clic introuvable")));

        if (!advertiserId.equals(campaign.advertiserId())) {
            throw refuse(sample, Raison.AUTRE_MARQUE, advertiserId,
                    new AccessDeniedException("Clic d'une campagne d'un autre advertiser"));
        }
        if (click.getCreatedAt().isBefore(now.minus(attributionWindow))) {
            throw refuse(sample, Raison.FENETRE_DEPASSEE, advertiserId,
                    new ConflictException("La fenêtre d'attribution est dépassée"));
        }

        if (!request.type().isPaidBy(campaign.payoutModel())) {
            throw refuse(sample, Raison.TYPE_INCOMPATIBLE, advertiserId,
                    new ConflictException("Le type " + request.type()
                            + " ne correspond pas au modèle " + campaign.payoutModel() + " de la campagne"));
        }

        // 3. La conversion
        // course sur UNIQUE_ORDER : c'est un doublon (deux envois simultanés)
        // 3. La conversion
        Conversion conversion;
        try {
            conversion = conversionRepository.saveAndFlush(new Conversion(request.clickId(), advertiserId,
                    request.orderId(), request.type(), now));
        } catch (DataIntegrityViolationException ex) {
            if (isConstraint(ex, UNIQUE_ORDER)) {
                // deux envois simultanés ont passé l'étape 1 : la contrainte UNIQUE tranche →
                // doublon
                metrics.postback(sample, Resultat.DOUBLON, Raison.AUCUNE);
                throw new ConflictException("Déclaration déjà en cours d'enregistrement : renvoyez-la");
            }
            throw ex;
        }

        // 4. La commission, dans la même transaction : budget épuisé → 409 et la
        // conversion est annulée
        try {
            commissionRecorder.create(campaign, click.getParticipationId(), click.getId(), conversion.getId());
        } catch (ConflictException budgetEpuise) { // create ne lève ConflictException que pour le budget
            throw refuse(sample, Raison.BUDGET_EPUISE, advertiserId, budgetEpuise);
        }

        log.atInfo()
                .setMessage("Conversion {} créée (advertiser {}, type {})")
                .addArgument(conversion.getId())
                .addArgument(advertiserId)
                .addArgument(request.type())
                .addKeyValue("event", "postback.accepte")
                .addKeyValue("resultat", "accepte")
                .addKeyValue("conversionId", conversion.getId())
                .addKeyValue("advertiserId", advertiserId)
                .addKeyValue("type", request.type())
                .log();
        metrics.postback(sample, Resultat.ACCEPTE, Raison.AUCUNE);
        return PostbackResult.created(conversion);
    }

    /** Refus d'un postback : log + métrique, puis renvoie l'exception à lever. */
    private RuntimeException refuse(Timer.Sample sample, Raison raison, Long advertiserId, RuntimeException ex) {
       
        log.atWarn()
                .setMessage("Postback refusé : {}")
                .addArgument(raison)
                .addKeyValue("event", "postback.refuse")
                .addKeyValue("resultat", "refuse")
                .addKeyValue("raison", raison)
                .addKeyValue("advertiserId", advertiserId)
                .log();
        metrics.postback(sample, Resultat.REFUSE, raison);
        return ex;
    }

    private static boolean isConstraint(DataIntegrityViolationException ex, String name) {
        return ex.getCause() instanceof ConstraintViolationException cve && name.equals(cve.getConstraintName());
    }

    /** Clic → participation → campagne (via l'API publique d'offer). */
    private Optional<CampaignInfo> campaignOf(Click click) {
        return participationRepository.findById(click.getParticipationId())
                .flatMap(participation -> offerApi.getCampaign(participation.getCampaignId()));
    }
}
