package com.affiliateLink.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;

/** Loi 09-08 : un parcours complet ne laisse ni email, ni mot de passe, ni token, ni nom dans les logs. */
@ExtendWith(OutputCaptureExtension.class)
class NoPersonalDataInLogsIT extends AbstractIntegrationTest {

    private static final String EMAIL = "sara.benali@confidentiel.ma";
    private static final String COMPANY = "Sara Benali Design";

    @Test
    void aFullJourneyLeavesNoPersonalDataInTheLogs(CapturedOutput output) throws Exception {
        long id = createAdvertiser(EMAIL, COMPANY);                   // inscription
        postAdvertiser(EMAIL, COMPANY);                               // email déjà pris (409)
        setProfileStatus(id, "ACTIVE");
        anonymousMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"mauvais-mdp-123\"}".formatted(EMAIL)));  // échec
        String token = accessTokenOf(EMAIL);                          // succès
        anonymousMvc.perform(get("/api/profiles/me").header("Authorization", "Bearer " + token));
        activePublisher();
        setProfileStatus(id, "SUSPENDED");                            // suspension + notification

        assertThat(output.getAll())
                .doesNotContain(EMAIL)
                .doesNotContain(PASSWORD)
                .doesNotContain("mauvais-mdp-123")
                .doesNotContain(token)
                .doesNotContain(COMPANY)
                .contains("profileId=" + id);                        // les événements restent tracés par id
    }
}