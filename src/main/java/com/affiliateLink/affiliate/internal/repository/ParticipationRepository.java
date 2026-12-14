package com.affiliateLink.affiliate.internal.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.affiliateLink.affiliate.internal.entity.Participation;

public interface ParticipationRepository extends JpaRepository<Participation, Long> {

    boolean existsByCampaignIdAndPublisherId(Long campaignId, Long publisherId);

    Optional<Participation> findByCodeAndActiveTrue(String code);

    /**
     * US8 : désactive en une seule requête toutes les participations encore actives
     * d'une campagne.
     * Idempotent (« AND active = true ») : rejouer l'événement met 0 ligne à jour.
     * return nombre de participations désactivées
     */
    // Queries ديال @Modifying كيمشيو ديريكت لقاعدة البيانات وكيبدلو فيها المعلومات
    // بلا ما يعلمو الذاكرة المؤقتة (Persistence Context). mais flekher kadir
    // clearAutomatically = true dir clear l Persistence Context
    @Modifying(flushAutomatically = true, clearAutomatically = true) // ملي كتديرها true، كتقول لـ JPA: "عافاك صيفط كاع
                                                                     // التغييرات اللي باقين معلقين فالذاكرة لقاعدة
                                                                     // البيانات (دير flush) قبل ما تنفذ هاد الـ Query
    @Query("UPDATE Participation p SET p.active = false WHERE p.campaignId = :campaignId AND p.active = true")
    int deactivateAllByCampaignId(@Param("campaignId") Long campaignId);
}