package com.affiliateLink.profile.internal.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.affiliateLink.profile.internal.entity.Profile;

public interface ProfileRepository extends JpaRepository <Profile, Long> {
     boolean existsByEmail(String email);

     // Profile abstract avec JOINED، Hibernate il va return correct sous-classe (Advertiser ou bien Publisher)، bash tkhdem getRole().
     Optional<Profile> findByEmail(String email);
}
