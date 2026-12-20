package com.affiliateLink.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;

import org.junit.jupiter.api.Test;

/** US8 : campagne en pause ou archivée → participations désactivées → liens 404 ; l'historique reste. */
class CampaignPauseDeactivatesParticipationsIT extends AbstractIntegrationTest {

    private static final Duration WAIT = Duration.ofSeconds(10);

    private long activeParticipationsOf(long campaignId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM affiliate_participations WHERE active AND campaign_id = ?", Long.class, campaignId);
    }

    private void awaitNoActiveParticipation(long campaignId) {
        await().atMost(WAIT).until(() -> activeParticipationsOf(campaignId) == 0);
    }

    @Test
    void aManualPauseDeactivatesEveryParticipationAndTheLinksStopRedirecting() throws Exception {
        long acme = activeAdvertiser("Acme");
        long campaign = activeCampaign(acme, "Sérum éclat");
        String codeOfSara = joinAndGetCode(campaign, activePublisher());
        joinAndGetCode(campaign, activePublisher());
        assertThat(activeParticipationsOf(campaign)).isEqualTo(2);

        changeCampaignStatus(campaign, "PAUSED");

        awaitNoActiveParticipation(campaign);
        anonymousMvc.perform(get("/api/r/{code}", codeOfSara)).andExpect(status().isNotFound());
    }

    @Test
    void anArchivedCampaignDeactivatesItsParticipationsToo() throws Exception {
        long campaign = activeCampaign(activeAdvertiser("Acme"), "Sérum éclat");
        joinAndGetCode(campaign, activePublisher());

        changeCampaignStatus(campaign, "ENDED");

        awaitNoActiveParticipation(campaign);
    }

    @Test
    void suspendingTheAdvertiserChainsUpToTheParticipations() throws Exception {
        long acme = activeAdvertiser("Acme");
        long campaign = activeCampaign(acme, "Sérum éclat");
        String code = joinAndGetCode(campaign, activePublisher());

        setProfileStatus(acme, "SUSPENDED");   // ProfileSuspended → PAUSED → CampagneMiseEnPause → inactive

        awaitNoActiveParticipation(campaign);
        anonymousMvc.perform(get("/api/r/{code}", code)).andExpect(status().isNotFound());
    }

    @Test
    void otherCampaignsKeepTheirParticipations() throws Exception {
        long paused = activeCampaign(activeAdvertiser("Acme"), "Sérum éclat");
        long untouched = activeCampaign(activeAdvertiser("North"), "Crème nuit");
        joinAndGetCode(paused, activePublisher());
        String code = joinAndGetCode(untouched, activePublisher());

        changeCampaignStatus(paused, "PAUSED");

        awaitNoActiveParticipation(paused);
        assertThat(activeParticipationsOf(untouched)).isEqualTo(1);
        anonymousMvc.perform(get("/api/r/{code}", code)).andExpect(status().is3xxRedirection());
    }
}