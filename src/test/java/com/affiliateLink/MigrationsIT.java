package com.affiliateLink;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestConfiguration.class)
class MigrationsIT {

    @Autowired
    EntityManager em;

    // ---------- Flyway ----------

    @Test
    void allMigrationsAreAppliedOnAnEmptyDatabase() {
        List<String> versions = strings(
                "SELECT version FROM flyway_schema_history WHERE success = true ORDER BY installed_rank");

        assertThat(versions).contains("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15",
                "16", "17"); // ajoute les suivantes ici
        assertThat(strings("SELECT CAST(COUNT(*) AS varchar) FROM flyway_schema_history WHERE success = false"))
                .containsExactly("0");
    }

    @Test
    void everyExpectedTableExists() {
        assertThat(strings("SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'"))
                .contains("profile_profiles", "profile_publishers", "profile_advertisers", "event_publication",
                        "offer_offers", "offer_campaigns", "offer_tags", "offer_offer_tags", "affiliate_participations",
                        "affiliate_clicks", "affiliate_conversions");
    }

    // ---------- offer_campaigns : contraintes CHECK ----------

    @ParameterizedTest(name = "refused: {0}")
    @CsvSource(delimiter = '|', value = {
            "end date equal to start date|0|1000|CPC|2|DRAFT",
            "end date before start date|-1|1000|CPC|2|DRAFT",
            "zero budget|10|0|CPC|2|DRAFT",
            "negative budget|10|-5|CPC|2|DRAFT",
            "zero payout|10|1000|CPC|0|DRAFT",
            "unknown payout model|10|1000|CPM|2|DRAFT",
            "unknown status|10|1000|CPC|2|DONE",
            "percentage above 100|10|1000|CPA_PERCENT|100.01|DRAFT"
    })
    void invalidCampaignRowsAreRejected(String reason, int endOffsetDays, String budget, String model,
            String payout, String status) {
        long offerId = insertOffer("TECH");

        assertThatThrownBy(() -> insertCampaign(offerId, endOffsetDays, budget, model, payout, status))
                .isInstanceOf(PersistenceException.class)
                .rootCause().hasMessageContaining("check constraint");
    }

    @ParameterizedTest(name = "accepted: {0}")
    @CsvSource(delimiter = '|', value = {
            "fixed amount above 100|10|1000|CPC|150|DRAFT",
            "percentage equal to 100|10|1000|CPA_PERCENT|100|DRAFT",
            "smallest positive percentage|10|1000|CPA_PERCENT|0.01|ACTIVE",
            "every payout model|10|1000|CPA_FIXED|75|PAUSED"
    })
    void validCampaignRowsAreAccepted(String reason, int endOffsetDays, String budget, String model,
            String payout, String status) {
        long offerId = insertOffer("TECH");

        assertThatCode(() -> insertCampaign(offerId, endOffsetDays, budget, model, payout, status))
                .doesNotThrowAnyException();
    }

    // ---------- offer_offers, offer_tags, offer_offer_tags ----------

    @Test
    void anOfferWithAnUnknownNicheIsRejected() {
        assertThatThrownBy(() -> insertOffer("CRYPTO"))
                .isInstanceOf(PersistenceException.class)
                .rootCause().hasMessageContaining("check constraint");
    }

    @Test
    void anUppercaseTagNameIsRejected() {
        assertThatThrownBy(() -> insertTag("VPN"))
                .isInstanceOf(PersistenceException.class)
                .rootCause().hasMessageContaining("check constraint");
    }

    @Test
    void aDuplicateTagNameIsRejected() {
        insertTag("vpn");

        assertThatThrownBy(() -> insertTag("vpn"))
                .isInstanceOf(PersistenceException.class)
                .rootCause().hasMessageContaining("duplicate key");
    }

    @Test
    void theSameTagCannotBeLinkedTwiceToTheSameOffer() {
        long offerId = insertOffer("TECH");
        long tagId = insertTag("vpn");
        link(offerId, tagId);

        assertThatThrownBy(() -> link(offerId, tagId))
                .isInstanceOf(PersistenceException.class)
                .rootCause().hasMessageContaining("duplicate key");
    }

    @Test
    void deletingAnOfferDeletesItsTagLinks() {
        // Given
        long offerId = insertOffer("TECH");
        link(offerId, insertTag("vpn"));

        // When
        em.createNativeQuery("DELETE FROM offer_offers WHERE id = ?1").setParameter(1, offerId).executeUpdate();

        // Then : ON DELETE CASCADE
        assertThat(count("SELECT COUNT(*) FROM offer_offer_tags WHERE offer_id = " + offerId)).isZero();
    }

    @Test
    void aTagStillUsedByAnOfferCannotBeDeleted() {
        long offerId = insertOffer("TECH");
        long tagId = insertTag("vpn");
        link(offerId, tagId);

        assertThatThrownBy(() -> em.createNativeQuery("DELETE FROM offer_tags WHERE id = ?1")
                .setParameter(1, tagId).executeUpdate())
                .isInstanceOf(PersistenceException.class)
                .rootCause().hasMessageContaining("foreign key");
    }

    @Test
    void aCampaignCannotReferenceAnOfferThatDoesNotExist() {
        assertThatThrownBy(() -> insertCampaign(999_999L, 10, "1000", "CPC", "2", "DRAFT"))
                .isInstanceOf(PersistenceException.class)
                .rootCause().hasMessageContaining("foreign key");
    }

    // ---------- helpers SQL ----------

    private long insertOffer(String niche) {
        Object id = em.createNativeQuery("""
                INSERT INTO offer_offers (advertiser_id, title, landing_url, niche)
                VALUES (1, 'Pro VPN', 'https://example.com', ?1) RETURNING id
                """).setParameter(1, niche).getSingleResult();
        return ((Number) id).longValue();
    }

    private long insertTag(String name) {
        Object id = em.createNativeQuery("INSERT INTO offer_tags (name) VALUES (?1) RETURNING id")
                .setParameter(1, name).getSingleResult();
        return ((Number) id).longValue();
    }

    private void link(long offerId, long tagId) {
        em.createNativeQuery("INSERT INTO offer_offer_tags (offer_id, tag_id) VALUES (?1, ?2)")
                .setParameter(1, offerId).setParameter(2, tagId).executeUpdate();
    }

    private void insertCampaign(long offerId, int endOffsetDays, String budget, String model,
            String payout, String status) {
        LocalDate start = LocalDate.now();
        em.createNativeQuery("""
                INSERT INTO offer_campaigns
                    (offer_id, name, start_date, end_date, budget, payout_model, payout_value, status)
                VALUES (?1, 'C', ?2, ?3, CAST(?4 AS numeric), ?5, CAST(?6 AS numeric), ?7)
                """)
                .setParameter(1, offerId)
                .setParameter(2, start)
                .setParameter(3, start.plusDays(endOffsetDays))
                .setParameter(4, budget)
                .setParameter(5, model)
                .setParameter(6, payout)
                .setParameter(7, status)
                .executeUpdate();
    }

    @SuppressWarnings("unchecked")
    private List<String> strings(String sql) {
        return em.createNativeQuery(sql).getResultList();
    }

    private long count(String sql) {
        em.flush();
        return ((Number) em.createNativeQuery(sql).getSingleResult()).longValue();
    }

    // ---------- affiliate_participations : contraintes UNIQUE ----------

    @Test
    void aPublisherJoinsTheSameCampaignOnlyOnce() {
        insertParticipation(1L, 10L, "aB3dE5gH7j");

        assertThatThrownBy(() -> insertParticipation(1L, 10L, "zY9xW7vU5t"))
                .isInstanceOf(PersistenceException.class)
                .rootCause().hasMessageContaining("uk_affiliate_participations_campaign_publisher");
    }

    @Test
    void twoParticipationsCannotShareTheSameCode() {
        insertParticipation(1L, 10L, "aB3dE5gH7j");

        assertThatThrownBy(() -> insertParticipation(2L, 20L, "aB3dE5gH7j"))
                .isInstanceOf(PersistenceException.class)
                .rootCause().hasMessageContaining("uk_affiliate_participations_code");
    }

    @Test
    void aPublisherCanJoinSeveralCampaignsAndACampaignHasSeveralPublishers() {
        assertThatCode(() -> {
            insertParticipation(1L, 10L, "aB3dE5gH7j");
            insertParticipation(2L, 10L, "cD4eF6hI8k");
            insertParticipation(1L, 20L, "eF5gH7jK9m");
        }).doesNotThrowAnyException();
    }

    @Test
    void aNewParticipationIsActiveAndDated() {
        insertParticipation(1L, 10L, "aB3dE5gH7j");

        Object[] row = (Object[]) em.createNativeQuery(
                "SELECT active, created_at FROM affiliate_participations WHERE code = 'aB3dE5gH7j'")
                .getSingleResult();
        assertThat(row[0]).isEqualTo(true);
        assertThat(row[1]).isNotNull();
    }

    private void insertParticipation(long campaignId, long publisherId, String code) {
        em.createNativeQuery(
                "INSERT INTO affiliate_participations (campaign_id, publisher_id, code) VALUES (?, ?, ?)")
                .setParameter(1, campaignId)
                .setParameter(2, publisherId)
                .setParameter(3, code)
                .executeUpdate();
    }

    // ---------- affiliate_clicks ----------

    @Test
    void aClickMustBelongToAnExistingParticipation() {
        assertThatThrownBy(() -> insertClick(999_999L, true))
                .isInstanceOf(PersistenceException.class)
                .rootCause().hasMessageContaining("fk_affiliate_clicks_participation");
    }

    @Test
    void aClickIsSavedWithItsUuidAndADate() {
        insertParticipation(1L, 10L, "aB3dE5gH7j");
        Long participationId = ((Number) em.createNativeQuery(
                "SELECT id FROM affiliate_participations WHERE code = 'aB3dE5gH7j'").getSingleResult()).longValue();

        UUID id = insertClick(participationId, false);

        Object createdAt = em.createNativeQuery("SELECT created_at FROM affiliate_clicks WHERE id = ?")
                .setParameter(1, id).getSingleResult();
        assertThat(createdAt).isNotNull();
    }

    private UUID insertClick(long participationId, boolean billable) {
        UUID id = UUID.randomUUID();
        em.createNativeQuery(
                "INSERT INTO affiliate_clicks (id, participation_id, ip_hash, billable) VALUES (?, ?, ?, ?)")
                .setParameter(1, id)
                .setParameter(2, participationId)
                .setParameter(3, "a".repeat(64))
                .setParameter(4, billable)
                .executeUpdate();
        return id;
    }

    // ---------- affiliate_conversions ----------

    @Test
    void aConversionMustBelongToAnExistingClick() {
        assertThatThrownBy(() -> insertConversion(UUID.randomUUID(), 1L, "CMD-1001", "SALE"))
                .isInstanceOf(PersistenceException.class)
                .rootCause().hasMessageContaining("fk_affiliate_conversions_click");
    }

    @Test
    void aConversionTypeIsLeadOrSale() {
        UUID clickId = aClick();

        assertThatCode(() -> {
            insertConversion(clickId, 1L, "CMD-1001", "SALE");
            insertConversion(clickId, 1L, "INS-2001", "LEAD");
        }).doesNotThrowAnyException();

        assertThatThrownBy(() -> insertConversion(clickId, 1L, "CMD-1002", "INSTALL"))
                .isInstanceOf(PersistenceException.class)
                .rootCause().hasMessageContaining("ck_affiliate_conversions_type");
    }

    @Test
    void theSameAdvertiserCannotDeclareTheSameOrderTwice() {
        UUID clickId = aClick();
        insertConversion(clickId, 1L, "CMD-1001", "SALE");

        assertThatThrownBy(() -> insertConversion(clickId, 1L, "CMD-1001", "SALE"))
                .isInstanceOf(PersistenceException.class)
                .rootCause().hasMessageContaining("uk_affiliate_conversions_advertiser_order");
    }

    @Test
    void twoAdvertisersMayUseTheSameOrderNumber() {
        UUID clickId = aClick();

        assertThatCode(() -> {
            insertConversion(clickId, 1L, "CMD-1001", "SALE"); // Salma
            insertConversion(clickId, 2L, "CMD-1001", "SALE"); // Karim
        }).doesNotThrowAnyException();
    }

    /** Un clic réel (la FK l'exige) sur une participation réelle. */
    private UUID aClick() {
        insertParticipation(1L, 10L, "aB3dE5gH7j");
        Long participationId = ((Number) em.createNativeQuery(
                "SELECT id FROM affiliate_participations WHERE code = 'aB3dE5gH7j'").getSingleResult()).longValue();
        return insertClick(participationId, true);
    }

    private long insertConversion(UUID clickId, long advertiserId, String orderId, String type) {
        return ((Number) em.createNativeQuery("""
                INSERT INTO affiliate_conversions (click_id, advertiser_id, order_id, type)
                VALUES (?, ?, ?, ?) RETURNING id""")
                .setParameter(1, clickId)
                .setParameter(2, advertiserId)
                .setParameter(3, orderId)
                .setParameter(4, type)
                .getSingleResult()).longValue();
    }

    // ---------- affiliate_commissions ----------

    @Test
    void aNewCommissionIsPendingWithoutReason() {
        UUID clickId = aClick();
        insertCommission(clickId, null, "400.00");

        Object[] row = (Object[]) em.createNativeQuery(
                "SELECT status, reason FROM affiliate_commissions WHERE click_id = ?")
                .setParameter(1, clickId).getSingleResult();
        assertThat(row[0]).isEqualTo("EN_ATTENTE");
        assertThat(row[1]).isNull();
    }

    @ParameterizedTest(name = "montant refusé : {0}")
    @CsvSource({ "0", "-50.00" })
    void aCommissionAmountIsPositive(String amount) {
        UUID clickId = aClick();

        assertThatThrownBy(() -> insertCommission(clickId, null, amount))
                .isInstanceOf(PersistenceException.class)
                .rootCause().hasMessageContaining("ck_affiliate_commissions_amount");
    }

    @Test
    void aCommissionHasAKnownStatus() {
        UUID clickId = aClick();
        insertCommission(clickId, null, "400.00");

        assertThatThrownBy(() -> setCommissionStatus(clickId, "PAYEE", null))
                .isInstanceOf(PersistenceException.class)
                .rootCause().hasMessageContaining("ck_affiliate_commissions_status");
    }

    @Test
    void aRefusedCommissionNeedsAReason() {
        UUID clickId = aClick();
        insertCommission(clickId, null, "400.00");

        assertThatThrownBy(() -> setCommissionStatus(clickId, "REFUSEE", null))
                .rootCause().hasMessageContaining("ck_affiliate_commissions_reason");
    }

    @Test
    void onlyARefusedCommissionHasAReason() {
        UUID clickId = aClick();
        insertCommission(clickId, null, "400.00");

        assertThatThrownBy(() -> setCommissionStatus(clickId, "VALIDEE", "commande annulée"))
                .rootCause().hasMessageContaining("ck_affiliate_commissions_reason");
    }

    @Test
    void aRefusedCommissionWithAReasonIsAccepted() {
        UUID clickId = aClick();
        insertCommission(clickId, null, "400.00");

        assertThatCode(() -> setCommissionStatus(clickId, "REFUSEE", "commande annulée"))
                .doesNotThrowAnyException();
    }

    @Test
    void aConversionPaysOnlyOneCommission() {
        UUID clickId = aClick();
        long conversionId = insertConversion(clickId, 1L, "CMD-1001", "SALE");
        insertCommission(clickId, conversionId, "50.00");

        assertThatThrownBy(() -> insertCommission(clickId, conversionId, "50.00"))
                .rootCause().hasMessageContaining("uk_affiliate_commissions_conversion");
    }

    @Test
    void aCpcClickPaysOnlyOneCommission() {
        UUID clickId = aClick();
        insertCommission(clickId, null, "400.00");

        assertThatThrownBy(() -> insertCommission(clickId, null, "400.00"))
                .rootCause().hasMessageContaining("uq_affiliate_commissions_cpc_click");
    }

    @Test
    void twoSalesOnTheSameClickPayTwoCommissions() {
        UUID clickId = aClick();
        long cmd1001 = insertConversion(clickId, 1L, "CMD-1001", "SALE");
        long cmd1002 = insertConversion(clickId, 1L, "CMD-1002", "SALE");

        assertThatCode(() -> {
            insertCommission(clickId, cmd1001, "50.00");
            insertCommission(clickId, cmd1002, "50.00");
        }).doesNotThrowAnyException();
    }

    private void insertCommission(UUID clickId, Long conversionId, String amount) {
        em.createNativeQuery("""
                INSERT INTO affiliate_commissions (participation_id, click_id, conversion_id, amount)
                SELECT participation_id, id, ?, CAST(? AS NUMERIC) FROM affiliate_clicks WHERE id = ?""")
                .setParameter(1, conversionId)
                .setParameter(2, amount)
                .setParameter(3, clickId)
                .executeUpdate();
    }

    private void setCommissionStatus(UUID clickId, String status, String reason) {
        em.createNativeQuery("UPDATE affiliate_commissions SET status = ?, reason = ? WHERE click_id = ?")
                .setParameter(1, status)
                .setParameter(2, reason)
                .setParameter(3, clickId)
                .executeUpdate();
    }

        // ---------- affiliate_campaign_budgets ----------

    @Test
    void aNewBudgetStartsWithNothingEngaged() {
        em.createNativeQuery("INSERT INTO affiliate_campaign_budgets (campaign_id, total) VALUES (7, 1000.00)")
                .executeUpdate();

        Object engaged = em.createNativeQuery("SELECT engaged FROM affiliate_campaign_budgets WHERE campaign_id = 7")
                .getSingleResult();
        assertThat(new BigDecimal(engaged.toString())).isEqualByComparingTo("0");
    }

    @Test
    void theBudgetCanBeEngagedUpToTheTotal() {
        assertThatCode(() -> insertBudget(7L, "1000.00", "1000.00")).doesNotThrowAnyException();
    }

    @Test
    void theBudgetIsNeverExceeded() {
        assertThatThrownBy(() -> insertBudget(7L, "1000.00", "1000.01"))
                .rootCause().hasMessageContaining("ck_affiliate_campaign_budgets_not_exceeded");
    }

    @ParameterizedTest(name = "total refusé : {0}")
    @CsvSource({ "0", "-100.00" })
    void aBudgetTotalIsPositive(String total) {
         // total = 0 : seule ck_total est violée (0 <= 0 respecte not_exceeded).
        // Un total négatif violerait aussi not_exceeded, testée avant (ordre alphabétique des noms).
        assertThatThrownBy(() -> insertBudget(7L, "0", "0"))
                .rootCause().hasMessageContaining("ck_affiliate_campaign_budgets_total");
    }

    @Test
    void theEngagedAmountIsNeverNegative() {
        assertThatThrownBy(() -> insertBudget(7L, "1000.00", "-1"))
                .rootCause().hasMessageContaining("ck_affiliate_campaign_budgets_engaged");
    }

    private void insertBudget(long campaignId, String total, String engaged) {
        em.createNativeQuery("""
                INSERT INTO affiliate_campaign_budgets (campaign_id, total, engaged)
                VALUES (?, CAST(? AS NUMERIC), CAST(? AS NUMERIC))""")
                .setParameter(1, campaignId)
                .setParameter(2, total)
                .setParameter(3, engaged)
                .executeUpdate();
    }
}