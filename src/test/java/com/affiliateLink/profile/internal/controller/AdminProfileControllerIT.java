package com.affiliateLink.profile.internal.controller;

import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.affiliateLink.common.InvalidStatusTransitionException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.profile.internal.entity.ProfileStatus;
import com.affiliateLink.profile.internal.service.AdminProfileService;

import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.Role;

@WebMvcTest(AdminProfileController.class)
@AutoConfigureMockMvc(addFilters = false) // tests du contrôleur seul : la sécurité est testée à part
class AdminProfileControllerIT {

        @Autowired
        MockMvc mockMvc;
        @MockitoBean
        AdminProfileService adminProfileService;

        /**
         * Admin connecté (id 1) : le contrôleur lit son id
         * via @AuthenticationPrincipal.
         */
        private static final UsernamePasswordAuthenticationToken ADMIN = UsernamePasswordAuthenticationToken
                        .authenticated(new CurrentProfile(1L, Role.ADMIN), null, List.of());

        /**
         * Filtres désactivés : on place nous-mêmes l'admin dans le contexte de
         * sécurité.
         */
        @BeforeEach
        void loggedInAsAdmin() {
                SecurityContextHolder.getContext().setAuthentication(ADMIN);
        }

        @Test
        void changingTheStatusReturns204AndCallsTheService() throws Exception {
                mockMvc.perform(patch("/api/admin/profiles/3/status")
                                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                                .andExpect(status().isNoContent());

                verify(adminProfileService).updateStatus(3L, ProfileStatus.SUSPENDED, 1L);
        }

        @Test
        void anUnknownProfileReturns404() throws Exception {
                doThrow(new ResourceNotFoundException("Profil introuvable avec l'id : 99"))
                                .when(adminProfileService).updateStatus(99L, ProfileStatus.ACTIVE, 1L);

                mockMvc.perform(patch("/api/admin/profiles/99/status")
                                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                                .andExpect(problem(HttpStatus.NOT_FOUND));
        }

        @Test
        void aForbiddenTransitionReturns409() throws Exception {
                doThrow(new InvalidStatusTransitionException("Impossible de passer de ACTIVE à ACTIVE"))
                                .when(adminProfileService).updateStatus(3L, ProfileStatus.ACTIVE, 1L);

                mockMvc.perform(patch("/api/admin/profiles/3/status")
                                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                                .andExpect(problem(HttpStatus.CONFLICT));
        }

        @Test
        void anUnknownStatusValueReturns400() throws Exception {
                mockMvc.perform(patch("/api/admin/profiles/3/status")
                                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"XYZ\"}"))
                                .andExpect(problem(HttpStatus.BAD_REQUEST));

                verifyNoInteractions(adminProfileService);
        }

        @Test
        void aMissingStatusReturns400() throws Exception {
                mockMvc.perform(patch("/api/admin/profiles/3/status")
                                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                                .andExpect(problem(HttpStatus.BAD_REQUEST));

                verifyNoInteractions(adminProfileService);
        }

        private static final UsernamePasswordAuthenticationToken ADVERTISER = UsernamePasswordAuthenticationToken
                        .authenticated(new CurrentProfile(1L, Role.ADVERTISER), null, List.of());

        @BeforeEach
        void loggedInAsAdvertiser() {
                SecurityContextHolder.getContext().setAuthentication(ADVERTISER);
        }

        @AfterEach
        void logout() {
                SecurityContextHolder.clearContext();
        }
}