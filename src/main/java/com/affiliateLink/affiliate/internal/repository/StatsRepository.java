package com.affiliateLink.affiliate.internal.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.affiliateLink.affiliate.internal.entity.Participation;

/**
 * Tableaux de bord (US6) : agrégations en SQL, filtrées sur l'identifiant issu du token.
 * Chaque table est agrégée séparément (CTE) puis jointe : une jointure directe clics × conversions × commissions
 * multiplierait les lignes et fausserait COUNT et SUM.
 */
public interface StatsRepository extends Repository<Participation, Long> {

    /** Une ligne par participation du publisher, la plus récente d'abord. */
    @Query(value = """
            WITH parts AS (
                SELECT id, campaign_id, code, created_at
                FROM affiliate_participations
                WHERE publisher_id = :publisherId
            ),
            clicks AS (
                SELECT k.participation_id,
                       COUNT(*)                                   AS clicks,
                       SUM(CASE WHEN k.billable THEN 0 ELSE 1 END) AS non_billable
                FROM affiliate_clicks k
                JOIN parts ON parts.id = k.participation_id
                GROUP BY k.participation_id
            ),
            conversions AS (
                SELECT k.participation_id, COUNT(*) AS conversions
                FROM affiliate_conversions v
                JOIN affiliate_clicks k ON k.id = v.click_id
                JOIN parts ON parts.id = k.participation_id
                GROUP BY k.participation_id
            ),
            commissions AS (
                SELECT c.participation_id,
                       SUM(CASE WHEN c.status = 'EN_ATTENTE' THEN c.amount END) AS pending,
                       SUM(CASE WHEN c.status = 'VALIDEE'    THEN c.amount END) AS validated,
                       SUM(CASE WHEN c.status = 'REFUSEE'    THEN c.amount END) AS refused
                FROM affiliate_commissions c
                JOIN parts ON parts.id = c.participation_id
                GROUP BY c.participation_id
            )
            SELECT parts.id                       AS "participationId",
                   parts.campaign_id              AS "campaignId",
                   parts.code                     AS "code",
                   COALESCE(cl.clicks, 0)         AS "clicks",
                   COALESCE(cl.non_billable, 0)   AS "nonBillableClicks",
                   COALESCE(cv.conversions, 0)    AS "conversions",
                   cm.pending                     AS "pending",
                   cm.validated                   AS "validated",
                   cm.refused                     AS "refused"
            FROM parts
            LEFT JOIN clicks cl      ON cl.participation_id = parts.id
            LEFT JOIN conversions cv ON cv.participation_id = parts.id
            LEFT JOIN commissions cm ON cm.participation_id = parts.id
            ORDER BY parts.created_at DESC, parts.id DESC
            """,
            countQuery = "SELECT COUNT(*) FROM affiliate_participations WHERE publisher_id = :publisherId",
            nativeQuery = true)
    Page<ParticipationStatsRow> participationStats(@Param("publisherId") Long publisherId, Pageable pageable);

    /**
     * Une ligne par campagne ayant au moins une participation. Les identifiants viennent d'OfferApi.campaignsOf
     * (filtré sur l'advertiser du token) ; ne jamais appeler avec une liste vide (IN () est invalide).
     */
    @Query(value = """
            WITH parts AS (
                SELECT id, campaign_id
                FROM affiliate_participations
                WHERE campaign_id IN (:campaignIds)
            ),
            clicks AS (
                SELECT parts.campaign_id,
                       COUNT(*)                                   AS clicks,
                       SUM(CASE WHEN k.billable THEN 0 ELSE 1 END) AS non_billable
                FROM affiliate_clicks k
                JOIN parts ON parts.id = k.participation_id
                GROUP BY parts.campaign_id
            ),
            conversions AS (
                SELECT parts.campaign_id, COUNT(*) AS conversions
                FROM affiliate_conversions v
                JOIN affiliate_clicks k ON k.id = v.click_id
                JOIN parts ON parts.id = k.participation_id
                GROUP BY parts.campaign_id
            ),
            commissions AS (
                SELECT parts.campaign_id,
                       SUM(CASE WHEN c.status = 'EN_ATTENTE' THEN c.amount END) AS pending,
                       SUM(CASE WHEN c.status = 'VALIDEE'    THEN c.amount END) AS validated,
                       SUM(CASE WHEN c.status = 'REFUSEE'    THEN c.amount END) AS refused
                FROM affiliate_commissions c
                JOIN parts ON parts.id = c.participation_id
                GROUP BY parts.campaign_id
            )
            SELECT ids.campaign_id               AS "campaignId",
                   COALESCE(cl.clicks, 0)        AS "clicks",
                   COALESCE(cl.non_billable, 0)  AS "nonBillableClicks",
                   COALESCE(cv.conversions, 0)   AS "conversions",
                   cm.pending                    AS "pending",
                   cm.validated                  AS "validated",
                   cm.refused                    AS "refused",
                   b.engaged                     AS "budgetEngaged",
                   b.total                       AS "budgetTotal"
            FROM (SELECT DISTINCT campaign_id FROM parts) ids
            LEFT JOIN clicks cl      ON cl.campaign_id = ids.campaign_id
            LEFT JOIN conversions cv ON cv.campaign_id = ids.campaign_id
            LEFT JOIN commissions cm ON cm.campaign_id = ids.campaign_id
            LEFT JOIN affiliate_campaign_budgets b ON b.campaign_id = ids.campaign_id
            """, nativeQuery = true)
    List<CampaignStatsRow> campaignStats(@Param("campaignIds") Collection<Long> campaignIds);
}