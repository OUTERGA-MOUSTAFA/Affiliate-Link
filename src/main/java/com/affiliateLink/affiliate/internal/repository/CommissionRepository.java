package com.affiliateLink.affiliate.internal.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.affiliateLink.affiliate.internal.entity.Commission;

import jakarta.persistence.LockModeType;

public interface CommissionRepository extends JpaRepository<Commission, Long> {

    /** SELECT ... FOR UPDATE : deux décisions simultanées sur la même commission passent l'une après l'autre. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Commission c WHERE c.id = :id")
    Optional<Commission> findByIdForUpdate(@Param("id") Long id);
}