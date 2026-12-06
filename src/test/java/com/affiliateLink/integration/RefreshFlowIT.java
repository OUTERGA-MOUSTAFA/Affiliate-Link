package com.affiliateLink.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

/** Parcours réel : login, logout, logout-all , refresh, rotation, réutilisation, suspension. */
class RefreshFlowIT extends AbstractIntegrationTest {

    private static final String PASSWORD = "Password123!";

    private record Tokens(String access, String refresh) {
    }

    private Tokens tokensOf(ResultActions result) throws Exception {
        String json = result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new Tokens(JsonPath.read(json, "$.accessToken"), JsonPath.read(json, "$.refreshToken"));
    }

    private Tokens login(String email) throws Exception {
        return tokensOf(anonymousMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD))));
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return anonymousMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"%s\"}".formatted(refreshToken)));
    }

    /** Publisher actif ; renvoie son email. */
    private String activePublisherEmail() throws Exception {
        String email = uniqueEmail();
        setProfileStatus(createPublisher(email), "ACTIVE");
        return email;
    }

    private ResultActions logout(String accessToken, String refreshToken) throws Exception {
        return anonymousMvc.perform(post("/api/auth/logout")
                .header("Authorization", "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"%s\"}".formatted(refreshToken)));
    }

    @Test
    void aRefreshGivesANewPairAndTheNewAccessTokenWorks() throws Exception {
        Tokens first = login(activePublisherEmail());

        Tokens second = tokensOf(refresh(first.refresh()));

        assertThat(second.refresh()).isNotEqualTo(first.refresh());
        anonymousMvc.perform(get("/api/offres").header("Authorization", "Bearer " + second.access()))
                .andExpect(status().isOk());
    }

    @Test
    void aRefreshTokenCanOnlyBeUsedOnce() throws Exception {
        Tokens first = login(activePublisherEmail());
        refresh(first.refresh()).andExpect(status().isOk());

        refresh(first.refresh()).andExpect(status().isUnauthorized());
    }

    @Test
    void reusingAnOldTokenAlsoRevokesTheNewOne() throws Exception {
        Tokens first = login(activePublisherEmail());
        Tokens second = tokensOf(refresh(first.refresh()));

        refresh(first.refresh()).andExpect(status().isUnauthorized()); // réutilisation détectée

        // Prouve que la révocation de toute la famille a été enregistrée malgré
        // l'exception (noRollbackFor)
        refresh(second.refresh()).andExpect(status().isUnauthorized());
        assertThat(count("SELECT COUNT(*) FROM profile_refresh_tokens WHERE revoked = false")).isZero();
    }

    @Test
    void aSuspendedProfileCannotRenewItsSession() throws Exception {
        String email = uniqueEmail();
        long id = createPublisher(email);
        setProfileStatus(id, "ACTIVE");
        Tokens tokens = login(email);

        setProfileStatus(id, "SUSPENDED");

        refresh(tokens.refresh()).andExpect(status().isUnauthorized());
    }

    @Test
    void anUnknownRefreshTokenIsRefused() throws Exception {
        refresh("token-invente").andExpect(status().isUnauthorized());
    }

    @Test
    void anAccessTokenCannotBeUsedAsARefreshToken() throws Exception {
        Tokens tokens = login(activePublisherEmail());

        refresh(tokens.access()) // le JWT à la place du refresh token
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.accessToken").doesNotExist()); // aucun token émis
    }

    @Test
    void afterLogoutTheRefreshTokenNoLongerWorks() throws Exception {
        Tokens tokens = login(activePublisherEmail());

        logout(tokens.access(), tokens.refresh()).andExpect(status().isNoContent());

        refresh(tokens.refresh()).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRequiresAnAccessToken() throws Exception {
        Tokens tokens = login(activePublisherEmail());

        anonymousMvc.perform(post("/api/auth/logout").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"%s\"}".formatted(tokens.refresh())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aUserCannotLogOutSomeoneElse() throws Exception {
        Tokens attacker = login(activePublisherEmail());
        Tokens victim = login(activePublisherEmail());

        logout(attacker.access(), victim.refresh()).andExpect(status().isNoContent()); // aucune info révélée

        refresh(victim.refresh()).andExpect(status().isOk()); // la session de la victime continue
    }

    @Test
    void loggingOutTwiceIsHarmless() throws Exception {
        Tokens tokens = login(activePublisherEmail());

        logout(tokens.access(), tokens.refresh()).andExpect(status().isNoContent());
        logout(tokens.access(), tokens.refresh()).andExpect(status().isNoContent());
    }

        private ResultActions logoutAll(String accessToken) throws Exception {
        return anonymousMvc.perform(post("/api/auth/logout-all").header("Authorization", "Bearer " + accessToken));
    }

    @Test
    void logoutEverywhereEndsTheSessionsOfAllDevices() throws Exception {
        String email = activePublisherEmail();
        Tokens laptop = login(email);
        Tokens phone = login(email);

        logoutAll(laptop.access()).andExpect(status().isNoContent());

        refresh(laptop.refresh()).andExpect(status().isUnauthorized());
        refresh(phone.refresh()).andExpect(status().isUnauthorized());   // l'autre appareil aussi
    }

    @Test
    void logoutEverywhereDoesNotTouchOtherProfiles() throws Exception {
        Tokens me = login(activePublisherEmail());
        Tokens someoneElse = login(activePublisherEmail());

        logoutAll(me.access()).andExpect(status().isNoContent());

        refresh(someoneElse.refresh()).andExpect(status().isOk());
    }

    @Test
    void logoutEverywhereRequiresAnAccessToken() throws Exception {
        anonymousMvc.perform(post("/api/auth/logout-all")).andExpect(status().isUnauthorized());
    }

        @Test
    void suspendingAProfileRevokesAllItsRefreshTokensInDatabase() throws Exception {
        String email = uniqueEmail();
        long id = createAdvertiser(email, "Acme");
        setProfileStatus(id, "ACTIVE");
        accessTokenOf(email);                 // 1er appareil
        accessTokenOf(email);                 // 2e appareil

        setProfileStatus(id, "SUSPENDED");

        assertThat(count("SELECT COUNT(*) FROM profile_refresh_tokens WHERE revoked = false AND profile_id = " + id))
                .isZero();
    }
}