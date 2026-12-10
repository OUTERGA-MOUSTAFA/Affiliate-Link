package com.affiliateLink.integration;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import static org.awaitility.Awaitility.await;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.util.UriComponentsBuilder;


import org.springframework.http.HttpHeaders;


import com.affiliateLink.PostgresTestConfiguration;
import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.Role;
import com.affiliateLink.profile.internal.entity.Admin;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import com.jayway.jsonpath.JsonPath;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
abstract class AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    protected JdbcTemplate jdbcTemplate;

    /**
     * Agit comme un ADMIN authentifié : ces tests vérifient le métier (offres,
     * campagnes,
     * suspension), pas la sécurité. Les règles d'accès sont testées dans
     * SecurityRulesIT.
     */
    protected MockMvc mockMvc;

    /**
     * Aucune identité : pour vérifier les refus 401 / 403 et le vrai parcours JWT.
     */
    protected MockMvc anonymousMvc;

    @BeforeEach
    void buildMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .defaultRequest(get("/").with(authentication(adminAuthentication())))
                .build();
        anonymousMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    private static UsernamePasswordAuthenticationToken adminAuthentication() {
        return UsernamePasswordAuthenticationToken.authenticated(
                new CurrentProfile(0L, Role.ADMIN), null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    protected static final String PASSWORD = "Password123!";

    /**
     * Agit comme l'advertiser donné (principal CurrentProfile, sans passer par le
     * login).
     */
    protected static RequestPostProcessor asAdvertiser(long advertiserId) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
                new CurrentProfile(advertiserId, Role.ADVERTISER), null,
                List.of(new SimpleGrantedAuthority("ROLE_ADVERTISER"))));
    }

    protected static RequestPostProcessor asPublisher(long publisherId) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
                new CurrentProfile(publisherId, Role.PUBLISHER), null,
                List.of(new SimpleGrantedAuthority("ROLE_PUBLISHER"))));
    }

    /**
     * Propriétaire de l'offre, ou 0 si elle n'existe pas (le test attend alors un
     * 404 du service).
     */
    private long ownerOfOffer(long offerId) {
        return jdbcTemplate.queryForList(
                "SELECT advertiser_id FROM offer_offers WHERE id = ?", Long.class, offerId)
                .stream().findFirst().orElse(0L);
    }

    private long ownerOfCampaign(long campaignId) {
        return jdbcTemplate.queryForList("""
                SELECT o.advertiser_id FROM offer_campaigns c JOIN offer_offers o ON o.id = c.offer_id
                WHERE c.id = ?""", Long.class, campaignId)
                .stream().findFirst().orElse(0L);
    }

    @BeforeEach
    void startFromAnEmptyDatabase() {
        // Les listeners @Async d'un test précédent (ProfileSuspended) peuvent encore
        // écrire :
        // on attend qu'ils aient fini, sinon TRUNCATE et le listener se bloquent
        // (deadlock).
        await().atMost(Duration.ofSeconds(10))
                .until(() -> count("SELECT COUNT(*) FROM event_publication WHERE completion_date IS NULL") == 0);

        jdbcTemplate.execute(
                """
                        TRUNCATE TABLE affiliate_campaign_budgets, affiliate_participations, affiliate_clicks, affiliate_conversions, affiliate_participations,
                                       offer_offer_tags, offer_campaigns, offer_offers, offer_tags,
                                       profile_refresh_tokens,
                                       profile_admins, profile_publishers, profile_advertisers, profile_profiles, event_publication
                         RESTART IDENTITY CASCADE""");
    }

    
    
    @Autowired
    private ProfileRepository profileRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    /** Admin ACTIVE en base (pas d'endpoint d'inscription pour les admins). */
    protected long activeAdmin(String email) {
        Admin admin = new Admin(email, passwordEncoder.encode(PASSWORD));
        admin.activate();
        return profileRepository.save(admin).getId();
    }

    protected long count(String sql) {
        return jdbcTemplate.queryForObject(sql, Long.class);
    }

    protected long idOf(ResultActions result) throws Exception {
        String json = result.andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    protected String uniqueEmail() {
        return UUID.randomUUID() + "@example.com";
    }

    /** Connexion réelle (vrai login, vrai JWT) ; renvoie l'access token. */
    protected String accessTokenOf(String email) throws Exception {
        String json = anonymousMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.accessToken");
    }
    // ---------- profile ----------

    protected ResultActions postAdvertiser(String email, String company) throws Exception {
        return mockMvc.perform(post("/api/advertisers").contentType(MediaType.APPLICATION_JSON).content(
                """
                        {"email":"%s","password":"Password123!","nomEntreprise":"%s","secteur":"Tech","siteWeb":"https://example.com"}
                        """
                        .formatted(email, company)));
    }

    protected long createAdvertiser(String email, String company) throws Exception {
        return idOf(postAdvertiser(email, company).andExpect(status().isCreated()));
    }

    protected ResultActions postPublisher(String email) throws Exception {
        return mockMvc.perform(post("/api/publishers").contentType(MediaType.APPLICATION_JSON).content(
                """
                        {"email":"%s","password":"Password123!","firstName":"Sara","lastName":"Alami","niche":"TECH","bio":"bio","country":"MA"}
                        """
                        .formatted(email)));
    }

    protected long createPublisher(String email) throws Exception {
        return idOf(postPublisher(email).andExpect(status().isCreated()));
    }

    protected ResultActions patchProfileStatus(long id, String target) throws Exception {
        return mockMvc.perform(patch("/api/admin/profiles/{id}/status", id)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + target + "\"}"));
    }

    protected void setProfileStatus(long id, String target) throws Exception {
        patchProfileStatus(id, target).andExpect(status().isNoContent());
    }

    protected long activeAdvertiser(String company) throws Exception {
        long id = createAdvertiser(uniqueEmail(), company);
        setProfileStatus(id, "ACTIVE");
        return id;
    }

    protected long activePublisher() throws Exception {
        long id = createPublisher(uniqueEmail());
        setProfileStatus(id, "ACTIVE");
        return id;
    }

    // ---------- offer ----------

    protected ResultActions postOffer(long advertiserId, String title, String niche, String... tags) throws Exception {
        String tagsJson = Arrays.stream(tags).map(tag -> "\"" + tag + "\"").collect(Collectors.joining(",", "[", "]"));
        return anonymousMvc.perform(post("/api/offres").with(asAdvertiser(advertiserId))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"title":"%s","description":"d","landingUrl":"https://example.com","niche":"%s","tags":%s}
                        """.formatted(title, niche, tagsJson)));
    }

    protected long createOffer(long advertiserId, String title, String niche, String... tags) throws Exception {
        return idOf(postOffer(advertiserId, title, niche, tags).andExpect(status().isCreated()));
    }

    // ---------- campaign ----------

    protected ResultActions postCampaign(long offerId, String name, LocalDate start, LocalDate end,
            String model, String payoutValue) throws Exception {
        return anonymousMvc
                .perform(post("/api/offres/{id}/campaigns", offerId).with(asAdvertiser(ownerOfOffer(offerId)))
                        .contentType(MediaType.APPLICATION_JSON).content(
                                """
                                        {"name":"%s","startDate":"%s","endDate":"%s","budget":1000.00,"payoutModel":"%s","payoutValue":%s}
                                        """
                                        .formatted(name, start, end, model, payoutValue)));
    }

    protected long createCampaign(long offerId, String name) throws Exception {
        return idOf(postCampaign(offerId, name, LocalDate.now(), LocalDate.now().plusDays(30), "CPC", "0.50")
                .andExpect(status().isCreated()));
    }

    protected ResultActions patchCampaignStatus(long id, String target) throws Exception {
        return anonymousMvc.perform(patch("/api/campaigns/{id}/status", id).with(asAdvertiser(ownerOfCampaign(id)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + target + "\"}"));
    }

    protected void changeCampaignStatus(long id, String target) throws Exception {
        patchCampaignStatus(id, target).andExpect(status().isNoContent());
    }

    // ---------- affiliate ----------

    protected ResultActions join(long campaignId, long publisherId) throws Exception {
        return anonymousMvc.perform(post("/api/campaigns/{campaignId}/participations", campaignId)
                .with(asPublisher(publisherId)));
    }

    /** Une offre par campagne : une offre n'a qu'une campagne ACTIVE à la fois (uq_offer_one_active_campaign). */
    protected long activeCampaign(long advertiserId, String name) throws Exception {
        long offerId = createOffer(advertiserId, name, "BEAUTY");
        long campaignId = createCampaign(offerId, name);
        changeCampaignStatus(campaignId, "ACTIVE");
        return campaignId;
    }

        /** Campagne ACTIVE avec ce modèle de rémunération (une offre par campagne). */
    protected long activeCampaign(long advertiserId, String name, String payoutModel, String payoutValue)
            throws Exception {
        long offerId = createOffer(advertiserId, name, "BEAUTY");
        long campaignId = idOf(postCampaign(offerId, name, LocalDate.now(), LocalDate.now().plusDays(30),
                payoutModel, payoutValue).andExpect(status().isCreated()));
        changeCampaignStatus(campaignId, "ACTIVE");
        return campaignId;
    }

    /** Un visiteur ouvre le lien d'affiliation : renvoie l'aff_click_id de la redirection 302. */
    protected UUID clickOn(String code) throws Exception {
        String location = anonymousMvc.perform(get("/r/{code}", code))
                .andExpect(status().isFound())
                .andReturn().getResponse().getHeader(HttpHeaders.LOCATION);
        return UUID.fromString(UriComponentsBuilder.fromUriString(location).build()
                .getQueryParams().getFirst("aff_click_id"));
    }

    protected String codeOf(long campaignId, long publisherId) {
        return jdbcTemplate.queryForObject(
                "SELECT code FROM affiliate_participations WHERE campaign_id = ? AND publisher_id = ?",
                String.class, campaignId, publisherId);
    }

        /** Le publisher rejoint la campagne ; renvoie son code d'affiliation. */
    protected String joinAndGetCode(long campaignId, long publisherId) throws Exception {
        String json = join(campaignId, publisherId).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.code");
    }
    // ---------- helpers ----------

    protected  long participationsOf(long campaignId, long publisherId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM affiliate_participations WHERE campaign_id = ? AND publisher_id = ?",
                Long.class, campaignId, publisherId);
    }
}