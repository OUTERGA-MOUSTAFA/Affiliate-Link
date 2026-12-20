package com.affiliateLink.affiliate.internal.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Active PostbackProperties : un bean injectable, rempli depuis affiliate.postback.* et validé au démarrage. */
@Configuration
@EnableConfigurationProperties({ AffiliateProperties.class, PostbackProperties.class })
class AffiliateConfig {
}