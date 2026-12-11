package com.affiliateLink.affiliate.internal.service.support;

import java.security.SecureRandom;

import org.springframework.stereotype.Component;

/** Code d'affiliation court, aléatoire et non devinable (lien /r/{code}). */
@Component
public class AffiliateCodeGenerator {

    static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    static final int LENGTH = 10;

    private final SecureRandom random = new SecureRandom();

    public String next() {
        StringBuilder code = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }
}