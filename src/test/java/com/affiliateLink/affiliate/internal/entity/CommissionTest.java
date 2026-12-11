package com.affiliateLink.affiliate.internal.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.affiliateLink.common.InvalidStatusTransitionException;

class CommissionTest {

    private static final String COMMANDE_ANNULEE = "commande annulée";

    // ---------- naissance ----------

    @Test
    void aNewCommissionIsPendingWithoutReason() {
        Commission commission = cmd1001();

        assertThat(commission.getStatus()).isEqualTo(CommissionStatus.EN_ATTENTE);
        assertThat(commission.isPending()).isTrue();
        assertThat(commission.getReason()).isNull();
    }

    // ---------- Scénario 5.1 : valider ----------

    @Test
    void salmaValidatesAPendingCommission() {
        Commission commission = cmd1001();

        commission.validate();

        assertThat(commission.getStatus()).isEqualTo(CommissionStatus.VALIDEE);
        assertThat(commission.getReason()).isNull();
        assertThat(commission.isPending()).isFalse();
    }

    // ---------- Scénario 5.2 : refuser ----------

    @Test
    void salmaRefusesAPendingCommissionWithAReason() {
        Commission commission = cmd1001();

        commission.refuse("  " + COMMANDE_ANNULEE + "  ");

        assertThat(commission.getStatus()).isEqualTo(CommissionStatus.REFUSEE);
        assertThat(commission.getReason()).isEqualTo(COMMANDE_ANNULEE);   // espaces retirés
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "   ", "\t" })
    void aRefusalWithoutReasonIsInvalidAndChangesNothing(String reason) {
        Commission commission = cmd1001();

        assertThatThrownBy(() -> commission.refuse(reason)).isInstanceOf(IllegalArgumentException.class);
        assertThat(commission.isPending()).isTrue();
        assertThat(commission.getReason()).isNull();
    }

    @Test
    void aReasonFitsInTheColumn() {
        Commission accepted = cmd1001();
        accepted.refuse("x".repeat(255));
        assertThat(accepted.getStatus()).isEqualTo(CommissionStatus.REFUSEE);

        Commission tooLong = cmd1001();
        assertThatThrownBy(() -> tooLong.refuse("x".repeat(256))).isInstanceOf(IllegalArgumentException.class);
        assertThat(tooLong.isPending()).isTrue();
    }

    // ---------- Scénario 5.2.5 : un statut final ne change plus ----------

    @Test
    void salmaCannotValidateARefusedCommission() {
        Commission commission = cmd1001();
        commission.refuse(COMMANDE_ANNULEE);

        assertThatThrownBy(commission::validate)
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("REFUSEE").hasMessageContaining("VALIDEE");
        assertThat(commission.getStatus()).isEqualTo(CommissionStatus.REFUSEE);
        assertThat(commission.getReason()).isEqualTo(COMMANDE_ANNULEE);
    }

    @Test
    void aRefusedCommissionCannotBeRefusedAgainSoTheBudgetIsNotReleasedTwice() {
        Commission commission = cmd1001();
        commission.refuse(COMMANDE_ANNULEE);

        assertThatThrownBy(() -> commission.refuse("autre motif"))
                .isInstanceOf(InvalidStatusTransitionException.class);
        assertThat(commission.getReason()).isEqualTo(COMMANDE_ANNULEE);   // le premier motif reste
    }

    @Test
    void aValidatedCommissionCannotBeRefused() {
        Commission commission = cmd1001();
        commission.validate();

        assertThatThrownBy(() -> commission.refuse(COMMANDE_ANNULEE))
                .isInstanceOf(InvalidStatusTransitionException.class);
        assertThat(commission.getStatus()).isEqualTo(CommissionStatus.VALIDEE);
        assertThat(commission.getReason()).isNull();
    }

    @Test
    void aValidatedCommissionCannotBeValidatedAgain() {
        Commission commission = cmd1001();
        commission.validate();

        assertThatThrownBy(commission::validate).isInstanceOf(InvalidStatusTransitionException.class);
    }

    @Test
    void theStatusIsCheckedBeforeTheReason() {
        Commission commission = cmd1001();
        commission.validate();

        // motif vide ET statut final : c'est le statut qui répond (409), pas le motif (400)
        assertThatThrownBy(() -> commission.refuse("")).isInstanceOf(InvalidStatusTransitionException.class);
    }

    // ---------- helpers ----------

    /** La commission de 50 MAD de la vente CMD-1001 (scénario 4.1). */
    private static Commission cmd1001() {
        return new Commission(1L, UUID.randomUUID(), 42L, new BigDecimal("50.00"),
                LocalDateTime.of(2026, 12, 11, 12, 0));
    }
}