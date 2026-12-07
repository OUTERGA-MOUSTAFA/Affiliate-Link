package com.affiliateLink.profile.internal.service.impliments;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.profile.internal.dto.MeResponse;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import com.affiliateLink.profile.internal.service.ProfileService;

@Service
public class ProfileServiceImpl implements ProfileService {

    private final ProfileRepository profileRepository;

    public ProfileServiceImpl(ProfileRepository profileRepository) {
        this.profileRepository = profileRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public MeResponse me(Long profileId) {
        return profileRepository.findById(profileId)
                .map(MeResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Profil introuvable"));
    }
}