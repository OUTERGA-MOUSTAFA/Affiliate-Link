package com.affiliateLink.affiliate.internal.controller;

import static com.affiliateLink.ProblemDetailMatchers.detail;
import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.affiliateLink.affiliate.internal.entity.Participation;
import com.affiliateLink.affiliate.internal.service.ParticipationService;
import com.affiliateLink.common.ConflictException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.Role;

@WebMvcTest(ParticipationController.class)
@AutoConfigureMockMvc(addFilters = false) // contrôleur seul : la règle hasRole('PUBLISHER') est testée en intégration
class ParticipationControllerIT {

    private static final long PUBLISHER_ID = 12L;

    @Autowired MockMvc mockMvc;
    @MockitoBean ParticipationService participationService;

    @BeforeEach
    void loggedInAsPublisher() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken
                .authenticated(new CurrentProfile(PUBLISHER_ID, Role.PUBLISHER), null, List.of()));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void joiningReturns201WithTheAffiliateLink() throws Exception {
        when(participationService.join(7L, PUBLISHER_ID)).thenReturn(new Participation(7L, PUBLISHER_ID, "aB3dE5gH7j"));

        mockMvc.perform(post("/api/campaigns/{campaignId}/participations", 7L))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.campaignId").value(7))
                .andExpect(jsonPath("$.code").value("aB3dE5gH7j"))
                .andExpect(jsonPath("$.link").value("http://localhost/api/r/aB3dE5gH7j"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.createdAt").exists());
    }

    @Test
    void thePublisherIdComesFromTheToken() throws Exception {
        when(participationService.join(7L, PUBLISHER_ID)).thenReturn(new Participation(7L, PUBLISHER_ID, "aB3dE5gH7j"));

        mockMvc.perform(post("/api/campaigns/{campaignId}/participations", 7L));

        verify(participationService).join(7L, PUBLISHER_ID);
    }

    @Test
    void aBusinessRefusalIsA409ProblemDetail() throws Exception {
        when(participationService.join(7L, PUBLISHER_ID))
                .thenThrow(new ConflictException("Une seule participation par campagne"));

        mockMvc.perform(post("/api/campaigns/{campaignId}/participations", 7L))
                .andExpect(problem(HttpStatus.CONFLICT))
                .andExpect(detail("Une seule participation par campagne"));
    }

    @Test
    void anUnknownCampaignIsA404ProblemDetail() throws Exception {
        when(participationService.join(99L, PUBLISHER_ID))
                .thenThrow(new ResourceNotFoundException("Campagne introuvable"));

        mockMvc.perform(post("/api/campaigns/{campaignId}/participations", 99L))
                .andExpect(problem(HttpStatus.NOT_FOUND))
                .andExpect(detail("Campagne introuvable"));
    }
}