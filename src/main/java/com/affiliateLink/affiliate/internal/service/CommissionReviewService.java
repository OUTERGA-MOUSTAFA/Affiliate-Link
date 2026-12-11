package com.affiliateLink.affiliate.internal.service;

import com.affiliateLink.affiliate.internal.entity.Commission;

public interface CommissionReviewService {
      // EN_ATTENTE → VALIDEE ; le montant reste engagé.
    Commission validate(Long commissionId);

    // EN_ATTENTE → REFUSEE ; le montant est rendu au budget de la campagne, dans la même transaction.
    Commission refuse(Long commissionId, String reason);
}
