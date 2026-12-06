package com.affiliateLink.profile.internal.service;

import com.affiliateLink.profile.internal.dto.MeResponse;

public interface ProfileService {
    /** Profil correspondant à l'id du token ; 404 s'il n'existe plus. */
    MeResponse me(Long profileId);
}