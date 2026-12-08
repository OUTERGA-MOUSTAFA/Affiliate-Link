package com.affiliateLink.affiliate.internal.repository;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.affiliateLink.affiliate.internal.entity.Click;
import com.affiliateLink.affiliate.internal.entity.Participation;

public interface ClickRepository extends JpaRepository<Click, UUID> {

    /**
     * Existe-t-il un clic facturable pour ce lien et ce visiteur depuis
     * {@code since} ?
     */
    boolean existsByParticipationIdAndIpHashAndBillableTrueAndCreatedAtAfter(
            Long participationId, String ipHash, LocalDateTime since);

   
}