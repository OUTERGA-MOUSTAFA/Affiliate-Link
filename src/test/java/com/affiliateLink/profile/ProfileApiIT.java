package com.affiliateLink.profile;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.PostgresTestConfiguration;
import com.affiliateLink.common.Niche;
import com.affiliateLink.profile.internal.entity.Advertiser;
import com.affiliateLink.profile.internal.entity.Publisher;
import com.affiliateLink.profile.internal.repository.AdvertiserRepository;
import com.affiliateLink.profile.internal.repository.PublisherRepository;

@ApplicationModuleTest
@Import(PostgresTestConfiguration.class)
@Transactional
class ProfileApiIT {

    @Autowired ProfileApi profileApi;
    @Autowired PublisherRepository publisherRepository;
    @Autowired AdvertiserRepository advertiserRepository;

    @Test
    void anActivePublisherIsActive() {
        Publisher publisher = newPublisher("amine@example.com");
        publisher.activate();
        Long id = publisherRepository.save(publisher).getId();

        assertThat(profileApi.isActivePublisher(id)).isTrue();
    }

    @Test
    void aPendingPublisherIsNotActive() {
        Long id = publisherRepository.save(newPublisher("nora@example.com")).getId();

        assertThat(profileApi.isActivePublisher(id)).isFalse();
    }

    @Test
    void aSuspendedPublisherIsNotActive() {
        Publisher publisher = newPublisher("youssef@example.com");
        publisher.activate();
        publisher.suspend();
        Long id = publisherRepository.save(publisher).getId();

        assertThat(profileApi.isActivePublisher(id)).isFalse();
    }

    @Test
    void anUnknownIdIsNotAnActivePublisher() {
        assertThat(profileApi.isActivePublisher(999_999L)).isFalse();
    }

    @Test
    void anActiveAdvertiserIsNotAnActivePublisher() {
        Advertiser advertiser = new Advertiser("salma@example.com", "123456789", "Salma Cosmetics", "Beauté",
                "https://salma.example.com");
        advertiser.activate();
        Long id = advertiserRepository.save(advertiser).getId();

        assertThat(profileApi.isActivePublisher(id)).isFalse();
    }

    private Publisher newPublisher(String email) {
        return new Publisher(email, "123456788", "Amine", "Idrissi", Niche.BEAUTY, "bio", "MA");
    }
}