package com.affiliateLink.affiliate.internal.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.affiliateLink.affiliate.internal.ratelimit.PostbackRateLimitInterceptor;

/** La limite de débit ne s'applique qu'aux postbacks : le reste de l'API n'est pas limité. */
@Configuration
class PostbackWebConfig implements WebMvcConfigurer {

    private final PostbackRateLimitInterceptor rateLimitInterceptor;

    PostbackWebConfig(PostbackRateLimitInterceptor rateLimitInterceptor) {
        this.rateLimitInterceptor = rateLimitInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(rateLimitInterceptor).addPathPatterns("/api/postbacks/**");
    }
}