package com.affiliateLink.profile.internal.controller;

import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.security.core.AuthenticationException;
import com.affiliateLink.profile.internal.dto.RefreshRequest;

import com.affiliateLink.profile.internal.dto.AuthResponse;
import com.affiliateLink.profile.internal.dto.LoginRequest;
import com.affiliateLink.profile.internal.security.AuthService;

@WebMvcTest(AuthController.class)
@AutoConfigureMockMvc(addFilters = false)
class AuthControllerIT {

    private static final String BODY = """
            {"email":"acme@mail.com","password":"Password123!"}""";

    @Autowired
    MockMvc mockMvc;
    @MockitoBean
    AuthService authService;

    private ResultActions login(String body) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions refresh(String body) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void validCredentialsReturn200WithBothTokens() throws Exception {
        when(authService.login(any(LoginRequest.class)))
                .thenReturn(AuthResponse.bearer("access", "refresh", Duration.ofMinutes(15)));

        login(BODY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access"))
                .andExpect(jsonPath("$.refreshToken").value("refresh"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900));
    }

    @Test
    void badCredentialsReturn401() throws Exception {
        when(authService.login(any(LoginRequest.class))).thenThrow(new BadCredentialsException("x"));

        login(BODY).andExpect(problem(HttpStatus.UNAUTHORIZED));// problem men ProblemDetailMatchers dyali
    }

    @Test
    void aPendingProfileGets403() throws Exception {
        when(authService.login(any(LoginRequest.class))).thenThrow(new DisabledException("x"));

        login(BODY).andExpect(problem(HttpStatus.FORBIDDEN));
    }

    @Test
    void aSuspendedProfileGets403() throws Exception {
        when(authService.login(any(LoginRequest.class))).thenThrow(new LockedException("x"));

        login(BODY).andExpect(problem(HttpStatus.FORBIDDEN));
    }

    @Test
    void aBlankPasswordReturns400WithoutCallingTheService() throws Exception {
        login("""
                {"email":"acme@mail.com","password":""}""")
                .andExpect(problem(HttpStatus.BAD_REQUEST));

        verifyNoInteractions(authService);
    }

    @Test
    void aValidRefreshTokenReturnsANewPair() throws Exception {
        when(authService.refresh(any(RefreshRequest.class)))
                .thenReturn(AuthResponse.bearer("access-2", "refresh-2", Duration.ofMinutes(15)));

        refresh("""
                {"refreshToken":"refresh-1"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-2"))
                .andExpect(jsonPath("$.refreshToken").value("refresh-2"));
    }

    @Test
    void aRefusedRefreshTokenReturns401() throws Exception {
        // InvalidRefreshTokenException n'est pas visible d'ici : n'importe quelle
        // AuthenticationException suffit
        when(authService.refresh(any(RefreshRequest.class))).thenThrow(new AuthenticationException("x") {
        });

        refresh("""
                {"refreshToken":"refresh-1"}""")
                .andExpect(problem(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void aMissingRefreshTokenReturns400WithoutCallingTheService() throws Exception {
        refresh("{}").andExpect(problem(HttpStatus.BAD_REQUEST));

        verifyNoInteractions(authService);
    }
}