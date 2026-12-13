package com.affiliateLink.common;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static com.affiliateLink.ProblemDetailMatchers.detailContains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import org.springframework.http.HttpHeaders;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.affiliateLink.ProblemDetailMatchers.detail;
import static com.affiliateLink.ProblemDetailMatchers.problem;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ThrowingController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void notFoundReturns404() throws Exception {
        mockMvc.perform(get("/test/not-found")).andExpect(status().isNotFound());
    }

    @Test
    void conflictReturns409() throws Exception {
        mockMvc.perform(get("/test/conflict")).andExpect(status().isConflict());
    }

    @Test
    void illegalArgumentReturns400() throws Exception {
        mockMvc.perform(get("/test/illegal")).andExpect(status().isBadRequest());
    }

    @Test
    void unexpectedErrorReturns500() throws Exception {
        mockMvc.perform(get("/test/boom")).andExpect(status().isInternalServerError());
    }

    @RestController
    static class ThrowingController {
        @GetMapping("/test/not-found")
        void notFound() {
            throw new ResourceNotFoundException("x");
        }
                @GetMapping("/test/too-many")
        void tooMany() {
            throw new RateLimitExceededException(48);
        }

        @GetMapping("/test/conflict")
        void conflict() {
            throw new ConflictException("x");
        }

        @GetMapping("/test/illegal")
        void illegal() {
            throw new IllegalArgumentException("x");
        }

        @GetMapping("/test/boom")
        void boom() {
            throw new IllegalStateException("x");
        }

        @GetMapping("/test/unauthenticated")
        void unauthenticated() {
            throw new BadCredentialsException("secret details");
        }

        @GetMapping("/test/locked")
        void locked() {
            throw new LockedException("x");
        }

        @GetMapping("/test/denied")
        void denied() {
            throw new AccessDeniedException("expression @PreAuthorize");
        }
    }

     @Test
    void anAuthenticationFailureReturns401WithAGenericMessage() throws Exception {
        mockMvc.perform(get("/test/unauthenticated"))
                .andExpect(problem(HttpStatus.UNAUTHORIZED))
                .andExpect(detail("Authentification refusée"));      // pas "secret details"
    }

    @Test
    void anInactiveProfileReturns403NotThe401OfItsParentException() throws Exception {
        // LockedException hérite d'AuthenticationException : le handler le plus précis gagne
        mockMvc.perform(get("/test/locked"))
                .andExpect(problem(HttpStatus.FORBIDDEN))
                .andExpect(detail("Profil non actif"));
    }

    @Test
    void anAccessDeniedReturns403AndNot500() throws Exception {
        mockMvc.perform(get("/test/denied"))
                .andExpect(problem(HttpStatus.FORBIDDEN))
                .andExpect(detail("Accès refusé"));                  // pas l'expression interne
    }

        @Test
    void aRateLimitReturns429WithRetryAfterInSeconds() throws Exception {
        mockMvc.perform(get("/test/too-many"))
                .andExpect(problem(HttpStatus.TOO_MANY_REQUESTS))
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "48"))
                .andExpect(detailContains("48"));
    }

    @Test
    void aRateLimitIsNotSwallowedByTheCatchAll500() throws Exception {
        // RateLimitExceededException hérite de RuntimeException : le handler le plus précis gagne
        mockMvc.perform(get("/test/too-many"))
                .andExpect(status().isTooManyRequests());
    }
}