package com.affiliateLink.common;

import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AccountStatusException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // ---- 404 ----
    @ExceptionHandler(ResourceNotFoundException.class)
    ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    // ---- 409 ----
    @ExceptionHandler({ ConflictException.class, DuplicateEmailException.class,
            InvalidStatusTransitionException.class })
    ProblemDetail handleConflict(RuntimeException ex) {
        // log.warn("Conflict: {}", ex.getMessage());
        log.atWarn()
                .setMessage("Conflict: {}")
                .addArgument(ex.getMessage())
                .addKeyValue("event", "requete.conflit")
                .log();
        return problem(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleIntegrity(DataIntegrityViolationException ex) {
        // seulement le nom de la contrainte : le message PostgreSQL contient les valeurs (ex. l'email)
        // ConstraintViolationException dyale  Hibernate pas annotation
        String constraint = (ex.getCause() instanceof ConstraintViolationException cve)// kaydir check l same type o kayrje3 variable men same type
                ? cve.getConstraintName()
                : ex.getMostSpecificCause().getClass().getSimpleName();
        // log.warn("Data integrity violation: {}", constraint);
        log.atWarn()
                .setMessage("Data integrity violation: {}")
                .addArgument(constraint)
                .addKeyValue("event", "requete.conflit_donnees")
                .addKeyValue("contrainte", constraint)
                .log();
        return problem(HttpStatus.CONFLICT, "The operation conflicts with existing data");
    }

    // ---- 400 ----
    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
        return problem(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    // Bean Validation: on liste les champs fautifs
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return handleExceptionInternal(ex,
                problem(HttpStatus.BAD_REQUEST, detail.isEmpty() ? "Validation failed" : detail),
                headers, status, request);
    }

    // ======== Sécurité (aussi utilisé par les EntryPoint / AccessDeniedHandler des filtres) ========
    // ---- 401 : non authentifié, identifiants incorrects, refresh token invalide

    @ExceptionHandler(AuthenticationException.class)
    ProblemDetail handleAuthentication(AuthenticationException ex) {
        // log.warn("Authentication refused: {}", ex.getClass().getSimpleName()); // ni email, ni token
        log.atWarn()
                .setMessage("Authentication refused: {}")
                .addArgument(ex.getClass().getSimpleName())
                .addKeyValue("event", "auth.refusee")
                .addKeyValue("exception", ex.getClass().getSimpleName())
                .log(); // ni email, ni token
        return problem(HttpStatus.UNAUTHORIZED, "Authentification refusée");
    }

    // ---- 403 : profil PENDING (DisabledException) ou SUSPENDED (LockedException)
    // AccountStatusException hérite d'AuthenticationException : ce handler, plus
    // précis, l'emporte (403, pas 401)
    @ExceptionHandler(AccountStatusException.class)
    ProblemDetail handleInactiveProfile(AccountStatusException ex) {
        // log.warn("Login refused: profile not active");
        log.atWarn()
                .setMessage("Login refused: profile not active")
                .addKeyValue("event", "login.refuse")
                .addKeyValue("raison", "PROFIL_NON_ACTIF")
                .log();
        return problem(HttpStatus.FORBIDDEN, "Profil non actif");
    }

    // ---- 403 : rôle ou propriété insuffisants (@PreAuthorize ou règle d'URL) ----
    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        return problem(HttpStatus.FORBIDDEN, "Accès refusé");
    }
        // ---- 429 : limite de débit ----
    @ExceptionHandler(RateLimitExceededException.class)
    ResponseEntity<ProblemDetail> handleRateLimit(RateLimitExceededException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(problem(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage()));
    }

    // ======== 500 : dernier filet, toujours en dernier ========
    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception ex) {
        // log.error("Unexpected error", ex);
        log.atError()
                .setCause(ex)
                .setMessage("Unexpected error")
                .addKeyValue("event", "erreur.inattendue")
                .addKeyValue("exception", ex.getClass().getName())
                .log();
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error");
    }

    private static ProblemDetail problem(HttpStatus status, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        return problem;
    }
}