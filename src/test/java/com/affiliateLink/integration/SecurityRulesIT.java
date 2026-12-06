package com.affiliateLink.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import static com.affiliateLink.ProblemDetailMatchers.problem;
import static com.affiliateLink.ProblemDetailMatchers.detail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import static org.assertj.core.api.Assertions.assertThat;
import org.springframework.test.web.servlet.MvcResult;
import java.util.Date;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.jayway.jsonpath.JsonPath;
import static com.affiliateLink.ProblemDetailMatchers.noInternalDetails;
/**
 * Règles de SecurityFilterChain vérifiées de bout en bout :
 * vrai login, vrai JWT, vrai JwtAuthenticationFilter.
 */
class SecurityRulesIT extends AbstractIntegrationTest {

    private static final String PASSWORD = "Password123!";

    @Value("${jwt.secret}")
    private String jwtSecret;

    /**
     * Token correctement signé avec la clé des tests, mais expiré depuis une heure.
     */
    private String expiredToken() {
        Instant past = Instant.now().minusSeconds(3600);
        return Jwts.builder()
                .subject("1")
                .claim("role", "ADMIN")
                .issuedAt(Date.from(past.minusSeconds(900)))
                .expiration(Date.from(past))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret)))
                .compact();
    }

    @Test
    void anExpiredTokenReturnsAProblemDetail401WithoutLeakingAnything() throws Exception {
        String token = expiredToken();

        anonymousMvc.perform(get("/api/offres").header("Authorization", "Bearer " + token))
                .andExpect(problem(HttpStatus.UNAUTHORIZED))
                .andExpect(detail("Authentification refusée"))
                .andExpect(noInternalDetails(token, "expired"));
    }

    /**
     * Crée un profil actif puis se connecte réellement pour obtenir un access
     * token.
     */
    private String accessTokenOf() throws Exception {
        String email = uniqueEmail();
        setProfileStatus(createPublisher(email), "ACTIVE");

        String json = anonymousMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.accessToken");
    }

    // ---------- routes publiques ----------

    @Test
    void registrationIsOpenWithoutToken() throws Exception {
        anonymousMvc
                .perform(post("/api/advertisers").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s","nomEntreprise":"Acme","secteur":"Tech"}"""
                                .formatted(uniqueEmail(), PASSWORD)))
                .andExpect(status().isCreated());
    }

    // ---------- 401 : identité inconnue ----------

    @Test
    void aProtectedRouteWithoutTokenReturns401() throws Exception {
        anonymousMvc.perform(get("/api/offres"))
                .andExpect(problem(HttpStatus.UNAUTHORIZED))
                .andExpect(detail("Authentification refusée"));
    }

    @Test
    void anInvalidTokenReturns401() throws Exception {
        anonymousMvc.perform(get("/api/offres").header("Authorization", "Bearer pas-un-jwt"))
                .andExpect(problem(HttpStatus.UNAUTHORIZED))
                .andExpect(detail("Authentification refusée"))
                .andExpect(noInternalDetails("pas-un-jwt"));
    }

    @Test
    void anExpiredOrBrokenTokenDoesNotBlockPublicRoutes() throws Exception {
        // un client qui renvoie un vieux token doit pouvoir se reconnecter
        String email = uniqueEmail();
        setProfileStatus(createAdvertiser(email, "Acme"), "ACTIVE");

        anonymousMvc.perform(post("/api/auth/login")
                .header("Authorization", "Bearer pas-un-jwt")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk());
    }

    @Test
    void anInvalidTokenOnAnAdminRouteGives401NotA403() throws Exception {
        // pas d'identité => "connecte-toi" (401), et non "tu n'as pas le droit" (403)
        anonymousMvc.perform(patch("/api/admin/profiles/{id}/status", 1)
                .header("Authorization", "Bearer pas-un-jwt")
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                .andExpect(problem(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void loginIsOpenWithoutToken() throws Exception {
        accessTokenOf(); // échouerait si /api/auth/login exigeait un token
    }

    @Test
    void theListOfAdvertisersIsNotPublic() throws Exception {
        // POST /api/advertisers est public, GET non
        anonymousMvc.perform(get("/api/advertisers")).andExpect(status().isUnauthorized());
    }

    @Test
    void anAdminRouteWithoutTokenReturns401() throws Exception {
        anonymousMvc.perform(patch("/api/admin/profiles/{id}/status", 1)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isUnauthorized());
    }

    // ---------- 200 / 403 : identité connue ----------

    @Test
    void aValidTokenOpensProtectedRoutes() throws Exception {
        String token = accessTokenOf();

        anonymousMvc.perform(get("/api/offres").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void aPublisherCannotSuspendAnAccount() throws Exception {
        String token = accessTokenOf();
        long victim = createAdvertiser(uniqueEmail(), "Acme");

        anonymousMvc.perform(patch("/api/admin/profiles/{id}/status", victim)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                .andExpect(problem(HttpStatus.FORBIDDEN))
                .andExpect(detail("Accès refusé")).andExpect(noInternalDetails(token));

        assertThat(count("SELECT COUNT(*) FROM profile_profiles WHERE status = 'PENDING' AND id = " + victim))
                .isEqualTo(1);
    }

    @Test
    void noHttpSessionIsCreated() throws Exception {
        String token = accessTokenOf();

        MvcResult result = anonymousMvc.perform(get("/api/offres").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(result.getRequest().getSession(false)).isNull(); // aucune session côté serveur
        assertThat(result.getResponse().getCookie("JSESSIONID")).isNull(); // aucun cookie envoyé au client
    }

    // ---------- format des erreurs d'authentification (chaîne réelle, sans mock)
    // ----------

    @Test
    void aWrongPasswordReturnsAProblemDetail401() throws Exception {
        String email = uniqueEmail();
        setProfileStatus(createAdvertiser(email, "Acme"), "ACTIVE");

        anonymousMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"mauvais-mot-de-passe\"}".formatted(email)))
                .andExpect(problem(HttpStatus.UNAUTHORIZED))
                .andExpect(detail("Authentification refusée")).andExpect(noInternalDetails("mauvais-mot-de-passe", "Bad credentials"));
    }

    @Test
    void anUnknownEmailGivesExactlyTheSameAnswerAsAWrongPassword() throws Exception {
        // pas d'énumération des comptes : même statut, même corps
        anonymousMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"inconnu@test.ma\",\"password\":\"%s\"}".formatted(PASSWORD)))
                .andExpect(problem(HttpStatus.UNAUTHORIZED))
                .andExpect(detail("Authentification refusée"));
    }

    @Test
    void aPendingProfileCannotLogInAndGetsAProblemDetail403() throws Exception {
        String email = uniqueEmail();
        createAdvertiser(email, "Acme"); // reste PENDING

        anonymousMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(problem(HttpStatus.FORBIDDEN))
                .andExpect(detail("Profil non actif"));
    }
}