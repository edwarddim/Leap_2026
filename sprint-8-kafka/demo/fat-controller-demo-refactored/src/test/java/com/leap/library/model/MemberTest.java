package com.leap.library.model;

import com.leap.library.exception.AccountSuspendedException;
import com.leap.library.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Plain JUnit: no Spring, no database, no MockMvc. Each test runs in milliseconds.
 * In the fat-controller version, these rules could only be tested through HTTP.
 */
class MemberTest {

    private Member standard() {
        return new Member("Test", "test@example.com", MembershipType.STANDARD);
    }

    @Test
    void newMemberIsActiveAndOwesNothing() {
        Member member = standard();
        assertThat(member.isActive()).isTrue();
        assertThat(member.getOutstandingFines()).isEqualByComparingTo("0");
    }

    @Test
    void standardMemberCanHoldThreeLoans() {
        assertThatCode(() -> standard().assertCanBorrow(2)).doesNotThrowAnyException();
        assertThatThrownBy(() -> standard().assertCanBorrow(3))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Loan limit of 3 reached");
    }

    @Test
    void premiumMemberCanHoldTenLoans() {
        Member premium = new Member("P", "p@example.com", MembershipType.PREMIUM);
        assertThatCode(() -> premium.assertCanBorrow(9)).doesNotThrowAnyException();
        assertThatThrownBy(() -> premium.assertCanBorrow(10)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void owingExactlyTenDollarsIsStillAllowed() {
        Member member = standard();
        member.chargeFine(new BigDecimal("10.00"));
        assertThatCode(() -> member.assertCanBorrow(0)).doesNotThrowAnyException();
    }

    @Test
    void owingMoreThanTenDollarsBlocksBorrowing() {
        Member member = standard();
        member.chargeFine(new BigDecimal("10.25"));
        assertThatThrownBy(() -> member.assertCanBorrow(0))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("10.25");
    }

    @Test
    void owingMoreThanTwentyFiveDollarsSuspendsTheAccount() {
        Member member = standard();
        member.chargeFine(new BigDecimal("25.00"));
        assertThat(member.isActive()).isTrue();

        member.chargeFine(new BigDecimal("0.25"));
        assertThat(member.isActive()).isFalse();
        assertThatThrownBy(() -> member.assertCanBorrow(0)).isInstanceOf(AccountSuspendedException.class);
    }

    @Test
    void payingEverythingReactivatesASuspendedAccount() {
        Member member = standard();
        member.chargeFine(new BigDecimal("30.00"));

        assertThat(member.payFines(new BigDecimal("10.00"))).isFalse();  // partial: still suspended
        assertThat(member.isActive()).isFalse();

        assertThat(member.payFines(new BigDecimal("20.00"))).isTrue();   // cleared: reactivated
        assertThat(member.isActive()).isTrue();
    }

    @Test
    void cannotOverpayOrPayNothing() {
        Member member = standard();
        member.chargeFine(new BigDecimal("5.00"));

        assertThatThrownBy(() -> member.payFines(new BigDecimal("5.01"))).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> member.payFines(BigDecimal.ZERO)).isInstanceOf(BusinessRuleException.class);
        assertThat(member.getOutstandingFines()).isEqualByComparingTo("5.00");
    }

    @Test
    void negativeFinesAreRejected() {
        assertThatThrownBy(() -> standard().chargeFine(new BigDecimal("-1")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
