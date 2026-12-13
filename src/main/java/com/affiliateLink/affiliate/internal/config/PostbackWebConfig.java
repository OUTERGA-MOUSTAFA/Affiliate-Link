package com.affiliateLink.affiliate.internal.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.affiliateLink.affiliate.internal.ratelimit.PostbackRateLimitInterceptor;
import com.affiliateLink.affiliate.internal.ratelimit.PostbackRateLimiter;

/**
 * La limite de débit ne s'applique qu'aux postbacks : le reste de l'API n'est pas limité.
 * ObjectProvider : un test @WebMvcTest charge ce WebMvcConfigurer mais pas le PostbackRateLimiter (@Component) ;
 * l'intercepteur n'est alors simplement pas enregistré, au lieu de faire échouer le contexte.
 */
@Configuration
class PostbackWebConfig implements WebMvcConfigurer {

    private final ObjectProvider<PostbackRateLimiter> rateLimiter;

    PostbackWebConfig(ObjectProvider<PostbackRateLimiter> rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        rateLimiter.ifAvailable(limiter -> registry
                .addInterceptor(new PostbackRateLimitInterceptor(limiter))
                .addPathPatterns("/api/postbacks/**"));
    }
}