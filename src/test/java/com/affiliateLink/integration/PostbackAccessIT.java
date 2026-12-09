package com.affiliateLink.integration;

import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

/** POST /api/postbacks : advertiser uniquement (scénario 3.3.5), token obligatoire. */
class PostbackAccessIT extends AbstractIntegrationTest {

    private static final String CMD_1001 = """
            {"clickId":"3f1c9a2e-7b4d-4c1a-9e2f-5d6a7b8c9d0e","orderId":"CMD-1001","type":"SALE"}""";

    @Test
    void amineWhoIsAPublisherCannotDeclare() throws Exception {
        long amine = activePublisher();

        anonymousMvc.perform(post("/api/postbacks").with(asPublisher(amine))
                        .contentType(MediaType.APPLICATION_JSON).content(CMD_1001))
                .andExpect(problem(HttpStatus.FORBIDDEN));

        assertThat(count("SELECT COUNT(*) FROM affiliate_conversions")).isZero();
    }

    @Test
    void withoutATokenTheRequestIsUnauthorized() throws Exception {
        anonymousMvc.perform(post("/api/postbacks")
                        .contentType(MediaType.APPLICATION_JSON).content(CMD_1001))
                .andExpect(problem(HttpStatus.UNAUTHORIZED));
    }
}