package com.affiliateLink.profile.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.profile.Role;
import com.affiliateLink.profile.internal.dto.MeResponse;
import com.affiliateLink.profile.internal.entity.Advertiser;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import com.affiliateLink.profile.internal.service.impliments.ProfileServiceImpl;

@ExtendWith(MockitoExtension.class)
class ProfileServiceImplTest {

    @Mock ProfileRepository profileRepository;
    @InjectMocks ProfileServiceImpl service;

    @Test
    void meReturnsTheCommonFieldsAndTheRoleOfTheProfile() {
        Advertiser advertiser = new Advertiser("acme@test.ma", "{bcrypt}hash", "Acme", "TECH", "https://acme.ma");
        ReflectionTestUtils.setField(advertiser, "id", 7L);
        when(profileRepository.findById(7L)).thenReturn(Optional.of(advertiser));

        MeResponse me = service.me(7L);

        assertThat(me.id()).isEqualTo(7L);
        assertThat(me.email()).isEqualTo("acme@test.ma");
        assertThat(me.role()).isEqualTo(Role.ADVERTISER);
    }

    @Test
    void aProfileThatNoLongerExistsGives404() {
        when(profileRepository.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.me(7L)).isInstanceOf(ResourceNotFoundException.class);
    }
}