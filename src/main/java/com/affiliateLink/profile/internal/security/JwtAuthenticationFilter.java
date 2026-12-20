package com.affiliateLink.profile.internal.security;

import java.io.IOException;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.affiliateLink.profile.CurrentProfile;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

//Authentifie la requête à partir du Bearer token, sans jamais répondre lui-même.
//  Token absent ou invalide : la requête continue en anonyme ; si la route est protégée,
//  l'AuthorizationFilter refuse et l'AuthenticationEntryPoint écrit le 401 (ProblemDetail).
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;

    JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length());
            try {
                authenticate(jwtService.parseAccessToken(token));
            } catch (JwtException | IllegalArgumentException e) {
                SecurityContextHolder.clearContext();
                // Seulement le type d'erreur : jamais le token (loi 09-08)
                // log.debug("Access token refused: {}", e.getClass().getSimpleName());
                log.atDebug()
                        .setMessage("Access token refused: {}")
                        .addArgument(e.getClass().getSimpleName())
                        .addKeyValue("event", "token.refuse")
                        .addKeyValue("exception", e.getClass().getSimpleName())
                        .log();
            }
        }

        chain.doFilter(request, response); // toujours : la décision appartient à l'AuthorizationFilter
    }

    private void authenticate(CurrentProfile current) {
        UsernamePasswordAuthenticationToken authentication = UsernamePasswordAuthenticationToken.authenticated(
                current, // principal : lu par @AuthenticationPrincipal
                null, // credentials : pas de mot de passe ici
                List.of(new SimpleGrantedAuthority("ROLE_" + current.role().name())));

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        // "UsernamePasswordAuthenticationToken [Principal=CurrentProfile[id=6,
        // role=ADVERTISER], Credentials=[PROTECTED], Authenticated=true, Details=null,
        // Granted Authorities=[ROLE_ADVERTISER]]"
    }
}
