package com.affiliateLink.affiliate.internal.service.support;

import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import com.affiliateLink.affiliate.internal.config.AffiliateProperties;

import java.nio.charset.StandardCharsets;

/**
 * Empreinte HMAC-SHA256 de l'IP du visiteur (loi 09-08 : l'IP n'est jamais
 * stockée ni journalisée).
 * Même IP → même empreinte : permet la règle des 10 minutes sans connaître
 * l'IP.
 */
@Component
public class IpHasher {

    private static final String ALGORITHM = "HmacSHA256";
    static final int MIN_KEY_BYTES = 32; // 256 bits, comme JWT_SECRET

    private final SecretKeySpec key;

    public IpHasher(AffiliateProperties properties) {
        byte[] secret = Base64.getDecoder().decode(properties.ipSecret());
        if (secret.length < MIN_KEY_BYTES) {
            // Le message ne contient jamais le secret
            throw new IllegalStateException("AFFILIATE_IP_SECRET doit faire au moins 32 octets");
        }
        this.key = new SecretKeySpec(secret, ALGORITHM);
    }

    /**
     * Retourne 64 caractères hexadécimaux. N'écrit jamais l'IP dans un log ni dans
     * une exception.
     */
    public String hash(String ip) {
        Objects.requireNonNull(ip, "ip");
        try {
            Mac mac = Mac.getInstance(ALGORITHM); // une instance par appel : Mac n'est pas thread-safe
            mac.init(key);
            byte[] digest = mac.doFinal(ip.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Hachage HMAC indisponible", e);
        }
    }
}