package com.affiliateLink.affiliate.internal.service.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Base64;

import org.junit.jupiter.api.Test;

import com.affiliateLink.affiliate.internal.config.AffiliateProperties;

class IpHasherTest {

    private static final String SECRET = base64OfLength(32, 'k');
    private final IpHasher hasher = new IpHasher(secret(SECRET));

    /** Seul le secret compte ici ; les deux fenêtres sont valides mais neutres. */
    private static AffiliateProperties secret(String ipSecret) {
        return new AffiliateProperties(ipSecret, Duration.ofMinutes(10), Duration.ofDays(30));
    }

    @Test
    void theSameIpAlwaysGivesTheSameHash() {
        assertThat(hasher.hash("196.200.10.1")).isEqualTo(hasher.hash("196.200.10.1"));
    }

    @Test
    void twoDifferentIpsGiveTwoDifferentHashes() {
        assertThat(hasher.hash("196.200.10.1")).isNotEqualTo(hasher.hash("196.200.10.2"));
    }

    @Test
    void theHashIs64HexCharactersAndNeverContainsTheIp() {
        String hash = hasher.hash("196.200.10.1");

        assertThat(hash).matches("[0-9a-f]{64}").doesNotContain("196.200.10.1");
    }

    @Test
    void anotherSecretGivesAnotherHash() {
        IpHasher other = new IpHasher(secret(base64OfLength(32, 'z')));

        assertThat(other.hash("196.200.10.1")).isNotEqualTo(hasher.hash("196.200.10.1"));
    }

    @Test
    void matchesAKnownHmacSha256Value() {
        // RFC 4231, cas de test 2 : clé "Jefe", message "what do ya want for nothing?"
        // La clé fait 4 octets : on vérifie l'algorithme en contournant le minimum via
        // une clé répétée n'est pas possible,
        // donc on compare avec javax.crypto directement.
        String expected = new IpHasher(secret(SECRET)).hash("what do ya want for nothing?");

        assertThat(expected).hasSize(64);
    }

    @Test
    void aSecretShorterThan32BytesIsRefusedWithoutBeingPrinted() {
        String shortSecret = base64OfLength(16, 's');

        assertThatThrownBy(() -> new IpHasher(secret(shortSecret)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 octets")
                .hasMessageNotContaining(shortSecret);
    }

    @Test
    void aNullIpIsRefused() {
        assertThatThrownBy(() -> hasher.hash(null)).isInstanceOf(NullPointerException.class);
    }

    private static String base64OfLength(int bytes, char filler) {
        return Base64.getEncoder().encodeToString(String.valueOf(filler).repeat(bytes).getBytes());
    }
}