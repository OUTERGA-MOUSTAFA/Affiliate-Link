package com.affiliateLink.profile.internal.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.Role;
import com.affiliateLink.profile.internal.entity.Advertiser;

class JwtAuthenticationFilterTest {

    private static final String SECRET = "dGVzdC1zZWNyZXQtYWZmaWxpYXRlbGluay0yNTZiaXRzIQ==";

    private final JwtService jwtService =
            new JwtService(new JwtProperties(SECRET, Duration.ofMinutes(15), Duration.ofDays(7)));
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService);

    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/offres");// request spring-test fake
    private final MockHttpServletResponse response = new MockHttpServletResponse();// responce spring-test fake 
    private final MockFilterChain chain = new MockFilterChain();// chain.getRequest() != null

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();   // le ThreadLocal survit d'un test à l'autre
    }

    private String validToken() {
        Advertiser advertiser = new Advertiser("acme@mail.com", "$2a$10$hash", "Acme", "Tech", "https://acme.com");
        ReflectionTestUtils.setField(advertiser, "id", 7L);
        return jwtService.generateAccessToken(ProfilePrincipal.from(advertiser));
    }

    private Authentication authentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }

    @Test
    void aValidTokenAuthenticatesTheRequest() throws Exception {
        request.addHeader("Authorization", "Bearer " + validToken());

        filter.doFilter(request, response, chain);

        assertThat(authentication().getPrincipal()).isEqualTo(new CurrentProfile(7L, Role.ADVERTISER));
        assertThat(authentication().getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_ADVERTISER");
        assertThat(authentication().getCredentials()).isNull();
        assertThat(chain.getRequest()).isNotNull();   // la requête a continué
    }

    @Test
    void withoutHeaderTheRequestContinuesAnonymously() throws Exception {
        filter.doFilter(request, response, chain);

        assertThat(authentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void anInvalidTokenLeavesTheRequestAnonymousWithoutRejectingIt() throws Exception {
        request.addHeader("Authorization", "Bearer pas-un-jwt");

        filter.doFilter(request, response, chain);

        assertThat(authentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();       // le filtre ne décide pas : l'AuthorizationFilter le fera
        assertThat(response.getStatus()).isEqualTo(200);   // aucun 401 écrit par le filtre
    }

    @Test
    void anotherSchemeThanBearerIsIgnored() throws Exception {
        request.addHeader("Authorization", "Basic YWNtZTpwYXNzd29yZA==");

        filter.doFilter(request, response, chain);

        assertThat(authentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
    }
}