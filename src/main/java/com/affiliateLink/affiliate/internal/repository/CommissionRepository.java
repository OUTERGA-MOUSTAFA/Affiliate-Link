package com.affiliateLink.affiliate.internal.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.affiliateLink.affiliate.internal.entity.Commission;

public interface CommissionRepository extends JpaRepository<Commission, Long> {
}