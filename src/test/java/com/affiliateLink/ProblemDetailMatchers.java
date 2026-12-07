package com.affiliateLink;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultMatcher;

import com.jayway.jsonpath.JsonPath;

public final class ProblemDetailMatchers {

    private ProblemDetailMatchers() {
    }

    // la réponse est bien un ProblemDetail avec le bon code, le bon titre et le bon content-type
    public static ResultMatcher problem(HttpStatus expected) {
        return result -> {
            status().is(expected.value()).match(result);
            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON).match(result);
            jsonPath("$.status").value(expected.value()).match(result);
            jsonPath("$.title").value(expected.getReasonPhrase()).match(result);
        };
    }

    public static ResultMatcher detail(String expected) {
        return jsonPath("$.detail").value(expected);
    }

    public static ResultMatcher detailContains(String part) {
        return result -> {
            String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
            String detail = JsonPath.read(body, "$.detail");
            assertThat(detail).contains(part);
        };
    }

    // Aucune fuite dans le corps : ni stack trace, ni nom de classe Java, ni contenu du JWT.
    // secrets : valeurs qui ne doivent jamais être renvoyées (ex. le token ou le mot de passe envoyés)
    public static ResultMatcher noInternalDetails(String... secrets) {
        return result -> {
            String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body)
                    .doesNotContain("Exception")             // BadCredentialsException, JwtException...
                    .doesNotContain("\tat ")                 // ligne de stack trace
                    .doesNotContain("\"trace\"")             // champ trace de Spring Boot
                    .doesNotContain("io.jsonwebtoken")       // bibliothèque JWT
                    .doesNotContain("com.affiliateLink")     // nos packages
                    .doesNotContain("org.springframework");
            for (String secret : secrets) {
                assertThat(body).doesNotContain(secret);
            }
        };
    }
}