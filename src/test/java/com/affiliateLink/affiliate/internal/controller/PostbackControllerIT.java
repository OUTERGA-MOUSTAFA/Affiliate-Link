package com.affiliateLink.affiliate.internal.controller;

import static com.affiliateLink.ProblemDetailMatchers.detail;
import static com.affiliateLink.ProblemDetailMatchers.detailContains;
import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.affiliateLink.affiliate.internal.dto.PostbackRequest;
import com.affiliateLink.affiliate.internal.entity.Conversion;
import com.affiliateLink.affiliate.internal.entity.ConversionType;
import com.affiliateLink.affiliate.internal.ratelimit.PostbackRateLimiter;
import com.affiliateLink.affiliate.internal.service.PostbackResult;
import com.affiliateLink.affiliate.internal.service.PostbackService;
import com.affiliateLink.common.ConflictException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.Role;
import com.affiliateLink.affiliate.internal.ratelimit.RateLimitDecision;

@WebMvcTest(PostbackController.class)
@AutoConfigureMockMvc(addFilters = false) // contrôleur seul : hasRole('ADVERTISER') est testé dans PostbackAccessIT
class PostbackControllerIT {

    private static final long SALMA = 1L;
    private static final UUID CLICK_ID = UUID.fromString("3f1c9a2e-7b4d-4c1a-9e2f-5d6a7b8c9d0e");
    private static final String CMD_1001 = """
            {"clickId":"3f1c9a2e-7b4d-4c1a-9e2f-5d6a7b8c9d0e","orderId":"CMD-1001","type":"SALE"}""";

    @MockitoBean
    PostbackRateLimiter rateLimiter; // la limite elle-même est testée dans PostbackRateLimitJourneyIT
    @Autowired
    MockMvc mockMvc;
    @MockitoBean
    PostbackService postbackService;

    @BeforeEach
    void loggedInAsSalma() {
        when(rateLimiter.tryAcquire(any())).thenReturn(RateLimitDecision.allow());
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken
                .authenticated(new CurrentProfile(SALMA, Role.ADVERTISER), null, List.of()));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    // ---------- 201 / 200 ----------

    @Test
    void aNewDeclarationReturns201WithTheConversion() throws Exception {
        when(postbackService.declare(eq(SALMA), any())).thenReturn(PostbackResult.created(conversion()));

        postback(CMD_1001)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.clickId").value(CLICK_ID.toString()))
                .andExpect(jsonPath("$.orderId").value("CMD-1001"))
                .andExpect(jsonPath("$.type").value("SALE"))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.advertiserId").doesNotExist())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION));
    }

    @Test
    void aDeclarationSentAgainReturns200WithTheSameConversion() throws Exception {
        when(postbackService.declare(eq(SALMA), any())).thenReturn(PostbackResult.alreadyDeclared(conversion()));

        postback(CMD_1001)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42));
    }

    // ---------- l'advertiser vient du token ----------

    @Test
    void theAdvertiserComesFromTheTokenEvenIfTheBodyClaimsAnother() throws Exception {
        when(postbackService.declare(eq(SALMA), any())).thenReturn(PostbackResult.created(conversion()));

        postback("""
                {"clickId":"3f1c9a2e-7b4d-4c1a-9e2f-5d6a7b8c9d0e","orderId":"CMD-1001","type":"SALE",
                 "advertiserId":2}""")
                .andExpect(status().isCreated());

        verify(postbackService).declare(SALMA, new PostbackRequest(CLICK_ID, "CMD-1001", ConversionType.SALE));
    }

    // ---------- 400 : corps invalide, le service n'est jamais appelé ----------

    @Test
    void aMissingClickIdIsA400() throws Exception {
        postback("""
                {"orderId":"CMD-1001","type":"SALE"}""")
                .andExpect(problem(HttpStatus.BAD_REQUEST))
                .andExpect(detailContains("clickId"));
        verifyNoInteractions(postbackService);
    }

    @Test
    void anUnknownTypeIsA400() throws Exception {
        postback("""
                {"clickId":"3f1c9a2e-7b4d-4c1a-9e2f-5d6a7b8c9d0e","orderId":"CMD-1001","type":"INSTALL"}""")
                .andExpect(problem(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(postbackService);
    }

    @Test
    void aClickIdThatIsNotAUuidIsA400() throws Exception {
        postback("""
                {"clickId":"abc","orderId":"CMD-1001","type":"SALE"}""")
                .andExpect(problem(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(postbackService);
    }

    // ---------- refus du service : ProblemDetail ----------

    @Test
    void anUnknownClickIsA404() throws Exception {
        when(postbackService.declare(eq(SALMA), any())).thenThrow(new ResourceNotFoundException("Clic introuvable"));

        postback(CMD_1001).andExpect(problem(HttpStatus.NOT_FOUND)).andExpect(detail("Clic introuvable"));
    }

    @Test
    void aClickOfAnotherBrandIsA403() throws Exception {
        when(postbackService.declare(eq(SALMA), any())).thenThrow(new AccessDeniedException("autre marque"));

        postback(CMD_1001).andExpect(problem(HttpStatus.FORBIDDEN)).andExpect(detail("Accès refusé"));
    }

    @Test
    void aBusinessRefusalIsA409() throws Exception {
        when(postbackService.declare(eq(SALMA), any()))
                .thenThrow(new ConflictException("La fenêtre d'attribution est dépassée"));

        postback(CMD_1001).andExpect(problem(HttpStatus.CONFLICT))
                .andExpect(detail("La fenêtre d'attribution est dépassée"));
    }

    // ---------- helpers ----------

    private ResultActions postback(String json) throws Exception {
        return mockMvc.perform(post("/api/postbacks").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static Conversion conversion() {
        Conversion conversion = new Conversion(CLICK_ID, SALMA, "CMD-1001", ConversionType.SALE,
                LocalDateTime.of(2026, 12, 9, 12, 0));
        ReflectionTestUtils.setField(conversion, "id", 42L); // simule l'id généré par PostgreSQL
        return conversion;
    }
}