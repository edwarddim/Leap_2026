package com.leap.library.model;

import com.leap.library.exception.ConflictException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Because Loan takes "today" as a parameter, we can test any date
 * (40 days late, exactly on time, ...) without touching the clock or the database.
 */
class LoanTest {

    private static final LocalDate JAN_1 = LocalDate.of(2026, 1, 1);

    private final Book book = new Book("Title", "Author", "isbn", 1);
    private final Member standard = new Member("S", "s@example.com", MembershipType.STANDARD);
    private final Member premium = new Member("P", "p@example.com", MembershipType.PREMIUM);

    @Test
    void openingALoanTakesACopyAndSetsTheDueDate() {
        Loan loan = Loan.open(standard, book, JAN_1);

        assertThat(loan.getDueDate()).isEqualTo(JAN_1.plusDays(14));
        assertThat(book.getAvailableCopies()).isZero();
        assertThat(loan.statusOn(JAN_1)).isEqualTo(LoanStatus.ON_LOAN);
    }

    @Test
    void premiumLoansLastTwentyEightDays() {
        assertThat(Loan.open(premium, book, JAN_1).getDueDate()).isEqualTo(JAN_1.plusDays(28));
    }

    @Test
    void noFineOnTheDueDate() {
        Loan loan = Loan.open(standard, book, JAN_1);   // due Jan 15
        assertThat(loan.calculateFine(LocalDate.of(2026, 1, 15))).isEqualByComparingTo("0");
        assertThat(loan.statusOn(LocalDate.of(2026, 1, 15))).isEqualTo(LoanStatus.ON_LOAN);
    }

    @Test
    void twentyFiveCentsPerDayLate() {
        Loan loan = Loan.open(standard, book, JAN_1);   // due Jan 15
        assertThat(loan.calculateFine(LocalDate.of(2026, 1, 21))).isEqualByComparingTo("1.50");
        assertThat(loan.statusOn(LocalDate.of(2026, 1, 21))).isEqualTo(LoanStatus.OVERDUE);
    }

    @Test
    void fineIsCappedAtTenDollars() {
        Loan loan = Loan.open(standard, book, JAN_1);
        assertThat(loan.calculateFine(JAN_1.plusDays(14 + 100))).isEqualByComparingTo("10.00");
    }

    @Test
    void premiumGracePeriodWaivesTheFirstTwoDays() {
        Loan loan = Loan.open(premium, book, JAN_1);    // due Jan 29
        assertThat(loan.calculateFine(LocalDate.of(2026, 1, 31))).isEqualByComparingTo("0");    // 2 days late
        assertThat(loan.calculateFine(LocalDate.of(2026, 2, 1))).isEqualByComparingTo("0.25");  // 3 days late
    }

    @Test
    void closingALoanChargesTheMemberAndReturnsTheCopy() {
        Loan loan = Loan.open(standard, book, JAN_1);

        loan.close(LocalDate.of(2026, 1, 21));

        assertThat(loan.getFineCharged()).isEqualByComparingTo("1.50");
        assertThat(loan.statusOn(LocalDate.of(2026, 1, 21))).isEqualTo(LoanStatus.RETURNED);
        assertThat(standard.getOutstandingFines()).isEqualByComparingTo("1.50");
        assertThat(book.getAvailableCopies()).isEqualTo(1);
    }

    @Test
    void cannotCloseALoanTwice() {
        Loan loan = Loan.open(standard, book, JAN_1);
        loan.close(JAN_1);

        assertThatThrownBy(() -> loan.close(JAN_1)).isInstanceOf(ConflictException.class);
    }
}
