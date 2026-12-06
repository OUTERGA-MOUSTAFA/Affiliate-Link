package com.affiliateLink.profile.internal.service;

import com.affiliateLink.profile.internal.entity.ProfileStatus;

public interface AdminProfileService {
     // actorId id de l'admin qui fait la demande (issu du token) 
    void updateStatus(Long id, ProfileStatus targetStatus, Long actorId);
}
