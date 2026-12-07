package com.affiliateLink;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;

/** Les niveaux de log dépendent du profil (application-{profil}.yml). */
class LoggingProfilesTest {

    @Configuration
    static class Empty {   // contexte vide : seul le système de log nous intéresse (pas de base, pas de web)
    }

    private ConfigurableApplicationContext startWith(String... profiles) {
        return new SpringApplicationBuilder(Empty.class)
                .web(WebApplicationType.NONE).profiles(profiles).run();
    }

    @Test
    void prodHasNoDebugAndKeepsSecurityQuiet() {
        try (ConfigurableApplicationContext ignored = startWith("prod")) {
            assertThat(LoggerFactory.getLogger("com.affiliateLink").isDebugEnabled()).isFalse();
            assertThat(LoggerFactory.getLogger("org.springframework.security").isInfoEnabled()).isFalse();
            assertThat(LoggerFactory.getLogger("org.springframework.security").isWarnEnabled()).isTrue();
        }
    }

    @Test
    void devShowsDebugForTheAppAndSecurity() {
        try (ConfigurableApplicationContext ignored = startWith("dev")) {
            assertThat(LoggerFactory.getLogger("com.affiliateLink").isDebugEnabled()).isTrue();
            assertThat(LoggerFactory.getLogger("org.springframework.security").isDebugEnabled()).isTrue();
        }
    }

    @Test
    void withoutProfileTheDefaultIsSafe() {
        try (ConfigurableApplicationContext ignored = startWith()) {
            assertThat(LoggerFactory.getLogger("com.affiliateLink").isDebugEnabled()).isFalse();
            assertThat(LoggerFactory.getLogger("org.springframework.security").isDebugEnabled()).isFalse();
        }
    }
}