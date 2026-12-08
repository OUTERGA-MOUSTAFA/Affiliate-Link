package com.affiliateLink.offer;

import java.math.BigDecimal;
import java.time.LocalDate;
// Vue publique d'une campagne, exposée aux autres modules.
public record CampaignInfo(
        Long id,
        Long offerId,
        Long advertiserId,
        String name,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal budget,
        String payoutModel,
        BigDecimal payoutValue,
        String status, 
        String landingUrl) {
}
