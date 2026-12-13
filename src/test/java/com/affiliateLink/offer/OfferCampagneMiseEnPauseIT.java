package com.affiliateLink.offer;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.Scenario;

import com.affiliateLink.PostgresTestConfiguration;
import com.affiliateLink.common.BudgetEpuise;
import com.affiliateLink.offer.CampagneMiseEnPause.Motif;
import com.affiliateLink.offer.internal.entity.CampaignStatus;
import com.affiliateLink.offer.internal.entity.Offer;
import com.affiliateLink.offer.internal.service.CampaignService;
import com.affiliateLink.profile.ProfileSuspended;

/** US8 : chaque sortie de l'état ACTIVE publie CampagneMiseEnPause, quel que soit le chemin. */
@ApplicationModuleTest
@Import(PostgresTestConfiguration.class)
class OfferCampagneMiseEnPauseIT extends OfferModuleSupportTest {

    private static final Duration WAIT = Duration.ofSeconds(10);

    @Autowired CampaignService campaignService;

    @Test
    void aManualPauseIsAnnounced(Scenario scenario) {
        long campaignId = activeCampaignOf(7L);

        scenario.stimulate(() -> campaignService.changeStatus(campaignId, CampaignStatus.PAUSED))
                .andWaitForEventOfType(CampagneMiseEnPause.class)
                .matching(e -> e.campaignId().equals(campaignId))
                .toArriveAndVerify(e -> {
                    assertThat(e.status()).isEqualTo("PAUSED");
                    assertThat(e.motif()).isEqualTo(Motif.MANUEL);
                });
    }

    @Test
    void anArchivedCampaignIsAnnouncedAsEnded(Scenario scenario) {
        long campaignId = activeCampaignOf(7L);

        scenario.stimulate(() -> campaignService.changeStatus(campaignId, CampaignStatus.ENDED))
                .andWaitForEventOfType(CampagneMiseEnPause.class)
                .toArriveAndVerify(e -> assertThat(e.status()).isEqualTo("ENDED"));
    }

    @Test
    void anExhaustedBudgetIsAnnouncedByTheListener(Scenario scenario) {
        long campaignId = activeCampaignOf(7L);

        scenario.publish(new BudgetEpuise(campaignId))
                .andWaitAtMost(WAIT)
                .andWaitForEventOfType(CampagneMiseEnPause.class)
                .toArriveAndVerify(e -> assertThat(e.motif()).isEqualTo(Motif.BUDGET_EPUISE));
    }

    @Test
    void aSuspendedAdvertiserAnnouncesEachPausedCampaign(Scenario scenario) {
        long campaignId = activeCampaignOf(7L);

        scenario.publish(new ProfileSuspended(7L))
                .andWaitAtMost(WAIT)
                .andWaitForEventOfType(CampagneMiseEnPause.class)
                .matching(e -> e.campaignId().equals(campaignId))
                .toArriveAndVerify(e -> assertThat(e.motif()).isEqualTo(Motif.SUSPENSION_ADVERTISER));
    }

    private long activeCampaignOf(long advertiserId) {
        saveOffer(advertiserId, CampaignStatus.ACTIVE);
        return campaignRepository.findByOfferAdvertiserIdAndStatus(advertiserId, CampaignStatus.ACTIVE)
                .get(0).getId();
    }

        @Test
    void activatingAnotherCampaignOfTheOfferAnnouncesTheReplacedOne(Scenario scenario) {
        Offer offer = saveOffer(7L, CampaignStatus.ACTIVE, CampaignStatus.DRAFT);
        long replaced = campaignRepository.findByOfferAdvertiserIdAndStatus(7L, CampaignStatus.ACTIVE).get(0).getId();
        long draft = offer.getCampaigns().stream()
                .filter(c -> c.getStatus() == CampaignStatus.DRAFT).findFirst().orElseThrow().getId();

        scenario.stimulate(() -> campaignService.changeStatus(draft, CampaignStatus.ACTIVE))
                .andWaitForEventOfType(CampagneMiseEnPause.class)
                .matching(e -> e.campaignId().equals(replaced))
                .toArriveAndVerify(e -> assertThat(e.motif()).isEqualTo(Motif.REMPLACEMENT));
    }
}