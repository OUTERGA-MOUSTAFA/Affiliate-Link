package com.affiliateLink.affiliate.internal.service.impliments;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.affiliate.internal.entity.Participation; 
import com.affiliateLink.affiliate.internal.repository.ParticipationRepository;
import com.affiliateLink.affiliate.internal.service.ParticipationService;
import com.affiliateLink.affiliate.internal.service.support.AffiliateCodeGenerator;
import com.affiliateLink.common.ConflictException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.ProfileApi;

@Service
@Transactional
public class ParticipationServiceImpl implements ParticipationService {

    private static final Logger log = LoggerFactory.getLogger(ParticipationServiceImpl.class);
    private static final String ACTIVE = "ACTIVE";

    private final ParticipationRepository participationRepository;
    private final ProfileApi profileApi;
    private final OfferApi offerApi;
    private final AffiliateCodeGenerator codeGenerator;
    public ParticipationServiceImpl(ParticipationRepository participationRepository, ProfileApi profileApi,
            OfferApi offerApi, AffiliateCodeGenerator codeGenerator) { 
        this.participationRepository = participationRepository;
        this.profileApi = profileApi;
        this.offerApi = offerApi;
        this.codeGenerator = codeGenerator;
    }

    @Override
    public Participation join(Long campaignId, Long publisherId) {
        if (!profileApi.isActivePublisher(publisherId)) {
            throw new ConflictException("Seul un publisher actif peut participer");
        }

        CampaignInfo campaign = offerApi.getCampaign(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne introuvable"));
        if (!ACTIVE.equals(campaign.status())) {
            throw new ConflictException("La campagne n'est pas active");
        }

        if (participationRepository.existsByCampaignIdAndPublisherId(campaignId, publisherId)) {
            throw new ConflictException("Une seule participation par campagne");
        }

        Participation participation;
        try {
            participation = participationRepository.saveAndFlush(
                    new Participation(campaignId, publisherId, codeGenerator.next()));
        } catch (DataIntegrityViolationException ex) {
            // deux demandes simultanées ont passé le contrôle exists : la contrainte UNIQUE tranche
            throw new ConflictException("Une seule participation par campagne");
        }

        // log.info("Participation {} créée pour la campagne {}", participation.getId(), campaignId);
        log.atInfo()
                .setMessage("Participation {} créée pour la campagne {}")
                .addArgument(participation.getId())
                .addArgument(campaignId)
                .addKeyValue("event", "participation.creee")
                .addKeyValue("participationId", participation.getId())
                .addKeyValue("campaignId", campaignId)
                .log();
        return participation;
    }
}