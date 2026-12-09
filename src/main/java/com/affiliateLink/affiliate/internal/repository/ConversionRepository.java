package com.affiliateLink.affiliate.internal.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.affiliateLink.affiliate.internal.entity.Conversion;

public interface ConversionRepository extends JpaRepository<Conversion, Long> {

    /** Déclaration déjà reçue de cette marque pour cette commande (idempotence). */
    Optional<Conversion> findByAdvertiserIdAndOrderId(Long advertiserId, String orderId);
}