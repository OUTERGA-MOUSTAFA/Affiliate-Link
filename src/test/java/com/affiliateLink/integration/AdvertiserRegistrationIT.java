package com.affiliateLink.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static com.affiliateLink.ProblemDetailMatchers.detail;
import static com.affiliateLink.ProblemDetailMatchers.noInternalDetails;
import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import com.jayway.jsonpath.JsonPath;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

class AdvertiserRegistrationIT extends AbstractIntegrationTest {

    // ============ AF-142 : inscription puis consultation ============

    @Test
    void anAdvertiserRegistersAsPendingThenItsProfileCanBeConsulted() throws Exception {
        // When
        long id = idOf(postAdvertiser("contact@acme.com", "Acme")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("contact@acme.com"))
                .andExpect(jsonPath("$.status").value("PENDING")));

        // Then
        mockMvc.perform(get("/api/advertisers/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.email").value("contact@acme.com"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void aRegisteredAdvertiserAppearsInTheList() throws Exception {
        createAdvertiser("contact@acme.com", "Acme");

        mockMvc.perform(get("/api/advertisers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void consultingAnUnknownProfileReturns404() throws Exception {
        mockMvc.perform(get("/api/advertisers/{id}", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void anInvalidRegistrationIsRefusedAndCreatesNoProfile() throws Exception {
        postAdvertiser("not-an-email", "Acme").andExpect(status().isBadRequest());

        Assertions.assertThat(count("SELECT COUNT(*) FROM profile_profiles")).isZero();
    }

    // ============ AF-143 : double inscription ============

    @Test
    void registeringTwiceWithTheSameEmailIsRefusedAndCreatesNothing() throws Exception {
        // Given
        createAdvertiser("contact@acme.com", "Acme");

        // When / Then
        postAdvertiser("contact@acme.com", "Another company")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        Assertions.assertThat(count("SELECT COUNT(*) FROM profile_profiles")).isEqualTo(1);
        Assertions.assertThat(count("SELECT COUNT(*) FROM profile_advertisers")).isEqualTo(1);
    }

    @Test
    void anEmailAlreadyUsedByAPublisherCannotRegisterAnAdvertiser() throws Exception {
        createPublisher("shared@example.com");

        postAdvertiser("shared@example.com", "Acme")
                .andExpect(problem(HttpStatus.CONFLICT))
                .andExpect(detail("Un compte existe déjà avec cet email"))
                .andExpect(noInternalDetails("shared@example.com"));

        Assertions.assertThat(count("SELECT COUNT(*) FROM profile_advertisers")).isZero();
    }

    @Test
    void anEmailAlreadyUsedByAnAdvertiserCannotRegisterAPublisher() throws Exception {
        createAdvertiser("shared@example.com", "Acme");

        postPublisher("shared@example.com").andExpect(status().isConflict());

        Assertions.assertThat(count("SELECT COUNT(*) FROM profile_publishers")).isZero();
    }

     @Test
    void roleAndStatusSentAtRegistrationAreIgnored() throws Exception {
        String json = anonymousMvc.perform(post("/api/advertisers").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s","nomEntreprise":"Sneaky","secteur":"TECH",
                                 "status":"ACTIVE","role":"ADMIN"}
                                """.formatted(uniqueEmail(), PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        long id = JsonPath.<Number>read(json, "$.id").longValue();
        // toujours PENDING (pas de validation contournée) et toujours un advertiser (pas d'admin)
        assertThat(count("SELECT COUNT(*) FROM profile_profiles WHERE status = 'PENDING' AND id = " + id)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM profile_advertisers WHERE id = " + id)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM profile_admins WHERE id = " + id)).isZero();
    }
}