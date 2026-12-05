package com.affiliateLink.profile.internal.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.profile.internal.entity.Admin;
import com.affiliateLink.profile.internal.repository.ProfileRepository;

/** Crée l'admin initial au démarrage s'il n'existe pas. Aucun secret dans le code. */
@Component
public class InitialAdminRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InitialAdminRunner.class);
    static final int MIN_PASSWORD_LENGTH = 10;   // même règle que l'inscription

    private final InitialAdminProperties properties;
    private final ProfileRepository profileRepository;
    private final PasswordEncoder passwordEncoder;

    public InitialAdminRunner(InitialAdminProperties properties, ProfileRepository profileRepository,
            PasswordEncoder passwordEncoder) {
        this.properties = properties;
        this.profileRepository = profileRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.isConfigured()) {
            log.warn("ADMIN_EMAIL / ADMIN_PASSWORD absents : aucun admin initial créé");
            return;
        }
        if (profileRepository.existsByEmail(properties.email())) {
            log.info("Admin initial déjà présent : rien à faire");
            return;
        }
        if (properties.password().length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                    "ADMIN_PASSWORD doit contenir au moins " + MIN_PASSWORD_LENGTH + " caractères");
        }
        Admin admin = new Admin(properties.email(), passwordEncoder.encode(properties.password()));
        admin.activate();
        log.info("Admin initial créé (id={})", profileRepository.save(admin).getId());
    }
}