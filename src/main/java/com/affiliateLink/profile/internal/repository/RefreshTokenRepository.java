package com.affiliateLink.profile.internal.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.affiliateLink.profile.internal.entity.RefreshToken;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /** Logout partout, suspension, réutilisation détectée. */
    @Modifying
    @Query("UPDATE RefreshToken t SET t.revoked = true WHERE t.profile.id = :profileId AND t.revoked = false")
    int revokeAllByProfileId(@Param("profileId") Long profileId);

    @Modifying
    @Query("DELETE FROM RefreshToken t WHERE t.expiresAt < :now")
    int deleteExpiredBefore(@Param("now") Instant now);
}