package com.affiliateLink.affiliate.internal.service.support;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.affiliateLink.affiliate.internal.repository.ClickRepository;

/**
 * Règle des 10 minutes : un clic est facturable s'il n'existe aucun clic facturable
 * pour le même lien et le même visiteur (ipHash) pendant la fenêtre configurée.
 */
@Component
public class BillableClickPolicy {

    private final ClickRepository clickRepository;
    private final Duration window;

    public BillableClickPolicy(ClickRepository clickRepository,
                               @Value("${affiliate.billable-click-window}") Duration window) {
        if (window == null || window.isZero() || window.isNegative()) {
            throw new IllegalStateException("affiliate.billable-click-window doit être une durée positive");
        }
        this.clickRepository = clickRepository;
        this.window = window;
    }

    public boolean isBillable(Long participationId, String ipHash, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        LocalDateTime since = now.minus(window);
        return !clickRepository.existsByParticipationIdAndIpHashAndBillableTrueAndCreatedAtAfter(
                participationId, ipHash, since);
    }

    Duration window() {   // visible pour les tests du même package
        return window;
    }
}