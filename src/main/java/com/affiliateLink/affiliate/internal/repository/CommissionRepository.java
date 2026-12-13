package com.affiliateLink.affiliate.internal.repository;

import java.util.Optional;

import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.affiliateLink.affiliate.internal.dto.PublisherCommission;
import com.affiliateLink.affiliate.internal.entity.Commission;

import jakarta.persistence.LockModeType;

public interface CommissionRepository extends JpaRepository<Commission, Long> {

    /**
     * SELECT ... FOR UPDATE : deux décisions simultanées sur la même commission
     * passent l'une après l'autre.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Commission c WHERE c.id = :id")
    Optional<Commission> findByIdForUpdate(@Param("id") Long id);

    /**
     * Commissions du publisher du token, la plus récente d'abord. Filtré en SQL via
     * la participation :
     * une commission n'a pas de publisherId, sa participation en a un.
     */
    @Query(value = """
            SELECT new com.affiliateLink.affiliate.internal.dto.PublisherCommission(
                       c.id, p.campaignId, c.amount, c.status, c.reason, c.createdAt)
            FROM Commission c
            JOIN Participation p ON p.id = c.participationId
            WHERE p.publisherId = :publisherId
            ORDER BY c.createdAt DESC, c.id DESC
            """, countQuery = """
            SELECT COUNT(c)
            FROM Commission c
            JOIN Participation p ON p.id = c.participationId
            WHERE p.publisherId = :publisherId
            """)
    Page<PublisherCommission> commissionsOfPublisher(@Param("publisherId") Long publisherId, Pageable pageable);
}