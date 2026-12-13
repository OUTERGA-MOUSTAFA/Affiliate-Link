package com.affiliateLink.affiliate.internal.ratelimit;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.affiliateLink.common.RateLimitExceededException;
import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.Role;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

//  had class dar idir check 9bel PostbackController
// ya3ni bin DispatcherServlet     o   PostbackController
// PostbackRateLimitInterceptor.preHandle
//  │      limiter.tryAcquire(3)
//  │        ├─ accepté → continue
//  │        └─ refusé  → throw RateLimitExceededException(48)
//  │                         → GlobalExceptionHandler → 429 

/**
 * Limite de débit des postbacks (US7), vérifiée avant la lecture du corps et avant le service :
 * une déclaration refusée (429) n'est pas traitée. Compte aussi les déclarations renvoyées (scénario 7.1.1).
 */
@Component
public class PostbackRateLimitInterceptor implements HandlerInterceptor {

    private final PostbackRateLimiter limiter;

    public PostbackRateLimitInterceptor(PostbackRateLimiter limiter) {
        this.limiter = limiter;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        // Seuls les advertisers sont comptés : sans token → 401 avant d'arriver ici ; un publisher → 403 (@PreAuthorize)
        if (authentication != null && authentication.getPrincipal() instanceof CurrentProfile current
                && current.role() == Role.ADVERTISER) {
            RateLimitDecision decision = limiter.tryAcquire(current.id());
            if (!decision.allowed()) {
                throw new RateLimitExceededException(decision.retryAfterSeconds());
            }
        }
        return true;
    }
}