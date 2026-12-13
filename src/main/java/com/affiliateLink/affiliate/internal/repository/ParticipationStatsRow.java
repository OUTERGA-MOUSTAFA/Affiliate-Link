package com.affiliateLink.affiliate.internal.repository;

import java.math.BigDecimal;

import com.affiliateLink.affiliate.internal.dto.CommissionTotals;
import com.affiliateLink.affiliate.internal.dto.ParticipationStats;

/** Une ligne de StatsRepository.participationStats : un getter par colonne (alias SQL entre guillemets). */
public interface ParticipationStatsRow {

    Long getParticipationId();
    Long getCampaignId();
    String getCode();
    Long getClicks();
    Long getNonBillableClicks();
    Long getConversions();
    BigDecimal getPending();       // NULL si aucune commission EN_ATTENTE
    BigDecimal getValidated();
    BigDecimal getRefused();

    default ParticipationStats toStats() {
        return new ParticipationStats(getParticipationId(), getCampaignId(), getCode(),
                getClicks(), getNonBillableClicks(), getConversions(),
                new CommissionTotals(getPending(), getValidated(), getRefused()));
    }
}