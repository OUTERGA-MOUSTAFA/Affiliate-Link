package com.affiliateLink.offer;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.Scenario;

import com.affiliateLink.PostgresTestConfiguration;
import com.affiliateLink.common.BudgetEpuise;
import com.affiliateLink.offer.internal.entity.Campaign;
import com.affiliateLink.offer.internal.entity.CampaignStatus;

/**
 * US8 : BudgetEpuise, publié par affiliate, met la campagne en pause dans offer
 * (vraie transaction, vrai thread).
 */
@ApplicationModuleTest
@Import(PostgresTestConfiguration.class)
class OfferBudgetEpuiseIT extends OfferModuleSupportTest {

    private static final Duration WAIT = Duration.ofSeconds(10);

    @Test
    void aBudgetEpuiseEventPausesTheCampaignAndCompletesItsPublication(Scenario scenario) {
        saveOffer(7L, CampaignStatus.ACTIVE);
        long serumEclat = campaignRepository.findByOfferAdvertiserIdAndStatus(7L, CampaignStatus.ACTIVE)
                .get(0).getId();

        scenario.publish(new BudgetEpuise(serumEclat))
                .andWaitAtMost(WAIT)
                .andWaitForStateChange(() -> statusOf(serumEclat), status -> status == CampaignStatus.PAUSED)
                .andVerify(status -> {
                    assertThat(publications(BudgetEpuise.class, false)).isZero(); // publication marquée terminée
                    assertThat(publications(BudgetEpuise.class, true)).isEqualTo(1); // publication marquée terminée
                });
    }

    @Test
    void anEventForAnAlreadyPausedCampaignStillCompletes(Scenario scenario) {
        saveOffer(7L, CampaignStatus.PAUSED);
        long serumEclat = campaignRepository.findByOfferAdvertiserIdAndStatus(7L, CampaignStatus.PAUSED)
                .get(0).getId();

        scenario.publish(new BudgetEpuise(serumEclat))
                .andWaitAtMost(WAIT)
                .andWaitForStateChange(() -> publications(BudgetEpuise.class, true), done -> done == 1)
                .andVerify(done -> {
                    assertThat(publications(BudgetEpuise.class, false)).isZero(); // pas de publication bloquée à
                                                                                  // rejouer
                    assertThat(statusOf(serumEclat)).isEqualTo(CampaignStatus.PAUSED);
                });
    }

    private CampaignStatus statusOf(long campaignId) {
        return campaignRepository.findById(campaignId).map(Campaign::getStatus).orElseThrow();
    }
}