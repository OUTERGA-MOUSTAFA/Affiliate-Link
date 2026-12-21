package com.affiliateLink.offer.internal.service.impliments;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.common.ConflictException;
import com.affiliateLink.common.InvalidStatusTransitionException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampagneMiseEnPause.Motif;
import com.affiliateLink.offer.internal.dto.CampaignCreateRequest;
import com.affiliateLink.offer.internal.dto.CampaignResponse;
import com.affiliateLink.offer.internal.entity.Campaign;
import com.affiliateLink.offer.internal.entity.CampaignStatus;
import com.affiliateLink.offer.internal.entity.Offer;
import com.affiliateLink.offer.internal.mapper.CampaignMapper;
import com.affiliateLink.offer.internal.repository.CampaignRepository;
import com.affiliateLink.offer.internal.repository.OfferRepository;

import com.affiliateLink.offer.internal.service.CampaignService;
import com.affiliateLink.profile.ProfileApi;

import com.affiliateLink.offer.internal.service.CampaignLifecycle;
import com.affiliateLink.offer.CampagneMiseEnPause.Motif;

@Service
@Transactional(readOnly = true) // les Queries li ghadare fhad class ghir dyale select safe.
// why: Performance Optimization
public class CampaignServiceImpl implements CampaignService {
    private static final Logger log = LoggerFactory.getLogger(CampaignServiceImpl.class);// had ghir bash nhet logs f
    // logs/affiliatelink.log

    private final CampaignRepository campaignRepository;
    private final OfferRepository offerRepository;
    private final CampaignMapper campaignMapper;
    private final ProfileApi profileApi;

    private final CampaignLifecycle campaignLifecycle;

    public CampaignServiceImpl(CampaignRepository campaignRepository, OfferRepository offerRepository,
            CampaignMapper campaignMapper, ProfileApi profileApi, CampaignLifecycle campaignLifecycle) {
        this.campaignLifecycle = campaignLifecycle;

        this.campaignRepository = campaignRepository;
        this.offerRepository = offerRepository;
        this.campaignMapper = campaignMapper;
        this.profileApi = profileApi;
    }

    @Override
    @Transactional
    public CampaignResponse create(Long offerId, CampaignCreateRequest request) {

        Offer offer = offerRepository.findById(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found: " + offerId));

        // advertiser should be active
        Long advertiserId = offer.getAdvertiserId();
        if (!profileApi.isActive(advertiserId)) {
            // log.warn("Campaign creation refused: advertiser {} is not active (offerId={})", advertiserId, offerId);
            log.atWarn()
                    .setMessage("Campaign creation refused: advertiser {} is not active (offerId={})")
                    .addArgument(advertiserId)
                    .addArgument(offerId)
                    .addKeyValue("event", "campagne.creation_refusee")
                    .addKeyValue("raison", "ADVERTISER_INACTIF")
                    .addKeyValue("advertiserId", advertiserId)
                    .addKeyValue("offerId", offerId)
                    .log();
            throw new ConflictException("Advertiser is not active");
        }

        // draft par default
        Campaign campaign = campaignMapper.toEntity(request);
        offer.addCampaign(campaign);

        Campaign saved = campaignRepository.save(campaign);
        // log.info("Campaign created: id={}, offerId={}, model={}", saved.getId(), offerId, saved.getPayoutModel());
        log.atInfo()
                .setMessage("Campaign created: id={}, offerId={}, model={}")
                .addArgument(saved.getId())
                .addArgument(offerId)
                .addArgument(saved.getPayoutModel())
                .addKeyValue("event", "campagne.creee")
                .addKeyValue("campaignId", saved.getId())
                .addKeyValue("offerId", offerId)
                .addKeyValue("modele", saved.getPayoutModel())
                .log();

        return campaignMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public void changeStatus(Long campingnId, CampaignStatus targeStatus) {

        Campaign campaign = campaignRepository.findById(campingnId).orElseThrow(
                () -> new ResourceNotFoundException("Campaign not found: " + campingnId));
        CampaignStatus previous = campaign.getStatus();
        try {
            switch (targeStatus) {
                case ACTIVE -> activate(campaign);
                case PAUSED -> campaignLifecycle.pause(campaign, Motif.MANUEL);// offerMetrics.pause(motif)
                case ENDED -> campaignLifecycle.end(campaign, Motif.MANUEL);
                default -> throw new InvalidStatusTransitionException("A campaign cannot go back to " + targeStatus);
            }
        } catch (InvalidStatusTransitionException e) {
            // log.warn("Campaign {} status change refused: {} -> {}", campingnId, previous, targeStatus);
            log.atWarn()
                    .setMessage("Campaign {} status change refused: {} -> {}")
                    .addArgument(campingnId)
                    .addArgument(previous)
                    .addArgument(targeStatus)
                    .addKeyValue("event", "campagne.transition_refusee")
                    .addKeyValue("campaignId", campingnId)
                    .addKeyValue("de", previous)
                    .addKeyValue("vers", targeStatus)
                    .log();
            throw e;
        }
        // log.info("Campaign {} status changed: {} -> {}", campingnId, previous, campaign.getStatus());
        log.atInfo()
                .setMessage("Campaign {} status changed: {} -> {}")
                .addArgument(campingnId)
                .addArgument(previous)
                .addArgument(campaign.getStatus())
                .addKeyValue("event", "campagne.statut_change")
                .addKeyValue("campaignId", campingnId)
                .addKeyValue("de", previous)
                .addKeyValue("vers", campaign.getStatus())
                .log();
    }

    // هذه الدالة تحتوي على شروط (Validations)، فإذا كان التاريخ قد فات أو الانتقال
    // ممنوع، فإنها ترمي استثناءً (Exception).
    private void activate(Campaign campaign) {
        campaignRepository.findByOfferIdAndStatus(campaign.getOffer().getId(), CampaignStatus.ACTIVE)
                .filter(current -> !current.getId().equals(campaign.getId()))
                .ifPresent(current -> {
                    // offerMetrics.pause(motif)
                    campaignLifecycle.pause(current, Motif.REMPLACEMENT); // l'ancienne campagne est annoncée
                    campaignRepository.saveAndFlush(current); // إلى قاعدة البيانات دون الانتظار حتى تنتهي الدالة تعني
                                                              // حفظ التعديلات وإرسالها فوراً
                    // why not save: bc hebernit يحتفظ بالتعديل في الذاكرة (تسمى Persistence
                    // Context) till method end and transaction be seccus then send it as Commit
                    // log.info("Campaign {} paused: replaced by {}", current.getId(), campaign.getId());
                    log.atInfo()
                            .setMessage("Campaign {} paused: replaced by {}")
                            .addArgument(current.getId())
                            .addArgument(campaign.getId())
                            .addKeyValue("event", "campagne.pause")
                            .addKeyValue("cause", "remplacement")
                            .addKeyValue("campaignId", current.getId())
                            .addKeyValue("remplaceePar", campaign.getId())
                            .log();
                });

        campaign.activate(); // كترمي exception إلا الانتقال ممنوع أو التاريخ فات
    }

    @Override
    @Transactional(readOnly = true)
    public List<CampaignResponse> findAll(CampaignStatus status, Long advertiserId) {
        List<Campaign> campaigns;
        if (advertiserId == null) {
            campaigns = (status == null)
                    ? campaignRepository.findAll()
                    : campaignRepository.findByStatus(status);
        } else {
            campaigns = (status == null)
                    ? campaignRepository.findByOfferAdvertiserId(advertiserId)
                    : campaignRepository.findByOfferAdvertiserIdAndStatus(advertiserId, status);
        }

        // log.debug("Campaign list requested: status={}, advertiserId={}", status, advertiserId);
        log.atDebug()
                .setMessage("Campaign list requested: status={}, advertiserId={}")
                .addArgument(status)
                .addArgument(advertiserId)
                .addKeyValue("event", "campagnes.liste")
                .addKeyValue("statut", status)
                .addKeyValue("advertiserId", advertiserId)
                .log();

        return campaigns.stream()
                .map(campaignMapper::toResponse)
                .toList();
    }
}
