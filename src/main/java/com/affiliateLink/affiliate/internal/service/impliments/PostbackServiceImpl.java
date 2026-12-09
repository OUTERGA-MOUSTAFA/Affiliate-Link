package com.affiliateLink.affiliate.internal.service.impliments;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.affiliate.internal.dto.PostbackRequest;
import com.affiliateLink.affiliate.internal.entity.Conversion;
import com.affiliateLink.affiliate.internal.repository.ConversionRepository;
import com.affiliateLink.affiliate.internal.service.PostbackResult;
import com.affiliateLink.affiliate.internal.service.PostbackService;
import com.affiliateLink.common.ConflictException;

@Service
@Transactional
public class PostbackServiceImpl implements PostbackService {

    private static final Logger log = LoggerFactory.getLogger(PostbackServiceImpl.class);
    static final String UNIQUE_ORDER = "uk_affiliate_conversions_advertiser_order";

    private final ConversionRepository conversionRepository;
    private final Clock clock;

    public PostbackServiceImpl(ConversionRepository conversionRepository, Clock clock) {
        this.conversionRepository = conversionRepository;
        this.clock = clock;
    }

    @Override
    public PostbackResult declare(Long advertiserId, PostbackRequest request) {
        // 1. Idempotence EN PREMIER : une déclaration renvoyée répond 200, même si le clic
        //    a depuis dépassé 30 jours ou si la campagne est en pause
        Optional<Conversion> existing =
                conversionRepository.findByAdvertiserIdAndOrderId(advertiserId, request.orderId());
        if (existing.isPresent()) {
            log.info("Postback déjà reçu : conversion {} (advertiser {})", existing.get().getId(), advertiserId);
            return PostbackResult.alreadyDeclared(existing.get());
        }

        // 2. Contrôles du clic (404, 403, 30 jours, modèle de rémunération) : tâches suivantes

        // 3. Création
        Conversion conversion;
        try {
            conversion = conversionRepository.saveAndFlush(new Conversion(request.clickId(), advertiserId,
                    request.orderId(), request.type(), LocalDateTime.now(clock)));
        } catch (DataIntegrityViolationException ex) {
            if (isConstraint(ex, UNIQUE_ORDER)) {
                // deux envois simultanés ont passé l'étape 1 : la contrainte UNIQUE tranche
                throw new ConflictException("Déclaration déjà en cours d'enregistrement : renvoyez-la");
            }
            throw ex;
        }

        log.info("Conversion {} créée (advertiser {}, type {})", conversion.getId(), advertiserId, request.type());
        return PostbackResult.created(conversion);
    }

    private static boolean isConstraint(DataIntegrityViolationException ex, String name) {
        return ex.getCause() instanceof ConstraintViolationException cve && name.equals(cve.getConstraintName());
    }
}