package com.affiliateLink.profile.internal.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.affiliateLink.profile.internal.dto.AdvertiserResponse;

/** Aucun toString ne contient l'email ni le mot de passe (loi 09-08). */
class SafeToStringTest {

    private static final String EMAIL = "sara@secret.ma";
    private static final String HASH = "$2a$10$secret-hash";

    @Test
    void anEntityNeverPrintsEmailOrPassword() {
        Advertiser advertiser = new Advertiser(EMAIL, HASH, "Acme", "TECH", "https://acme.ma");

        assertThat(advertiser.toString())
                .doesNotContain(EMAIL).doesNotContain(HASH)
                .contains("Advertiser").contains("ADVERTISER");
    }

    @Test
    void anAdminNeverPrintsEmailOrPassword() {
        assertThat(new Admin(EMAIL, HASH).toString()).doesNotContain(EMAIL).doesNotContain(HASH);
    }

    @Test
    void aResponseDtoNeverPrintsTheEmail() {
        AdvertiserResponse response = AdvertiserResponse.from(new Advertiser(EMAIL, HASH, "Acme", "TECH", null));

        assertThat(response.toString()).doesNotContain(EMAIL);
        assertThat(response.email()).isEqualTo(EMAIL);          // mais le JSON le contient toujours
    }
}