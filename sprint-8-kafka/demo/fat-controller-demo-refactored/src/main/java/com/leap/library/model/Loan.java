package com.leap.library.model;

import com.leap.library.exception.ConflictException;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * RICH MODEL: a loan knows its own status and is the ONE place the fine rule lives.
 *
 * Domain methods take {@code today} as a parameter instead of calling LocalDate.now(),
 * so they're pure and easy to unit test with any date.
 */
@Entity
public class Loan {

    static final BigDecimal DAILY_FINE = new BigDecimal("0.25");
    static final BigDecimal MAX_FINE = new BigDecimal("10.00");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private Member member;

    @ManyToOne(optional = false)
    private Book book;

    private LocalDate borrowedOn;
    private LocalDate dueDate;

    /** null while the book is still out. */
    private LocalDate returnedOn;

    private BigDecimal fineCharged;

    /** For JPA only. */
    protected Loan() {
    }

    /**
     * Opens a new loan: takes a copy off the shelf and sets the due date from the
     * member's tier. The caller must already have checked {@link Member#assertCanBorrow}.
     */
    public static Loan open(Member member, Book book, LocalDate today) {
        book.checkOut();

        Loan loan = new Loan();
        loan.member = member;
        loan.book = book;
        loan.borrowedOn = today;
        loan.dueDate = today.plusDays(member.getMembershipType().loanPeriodDays());
        return loan;
    }

    /** $0.25 per day late after the tier's grace period, capped at $10.00. */
    public BigDecimal calculateFine(LocalDate asOf) {
        long daysLate = ChronoUnit.DAYS.between(dueDate, asOf)
                - member.getMembershipType().gracePeriodDays();
        if (daysLate <= 0) {
            return BigDecimal.ZERO;
        }
        return DAILY_FINE.multiply(BigDecimal.valueOf(daysLate)).min(MAX_FINE);
    }

    /**
     * Returns the book: charges any fine to the member and puts the copy back on the shelf.
     *
     * @return the fine charged (zero if on time)
     */
    public BigDecimal close(LocalDate today) {
        if (!isOpen()) {
            throw new ConflictException("Loan " + id + " was already returned");
        }
        BigDecimal fine = calculateFine(today);
        returnedOn = today;
        fineCharged = fine;
        book.checkIn();
        member.chargeFine(fine);
        return fine;
    }

    public LoanStatus statusOn(LocalDate today) {
        if (!isOpen()) {
            return LoanStatus.RETURNED;
        }
        return today.isAfter(dueDate) ? LoanStatus.OVERDUE : LoanStatus.ON_LOAN;
    }

    public boolean isOpen() {
        return returnedOn == null;
    }

    public boolean isFor(Book other) {
        return book == other || (book.getId() != null && book.getId().equals(other.getId()));
    }

    public Long getId() {
        return id;
    }

    public Member getMember() {
        return member;
    }

    public Book getBook() {
        return book;
    }

    public LocalDate getBorrowedOn() {
        return borrowedOn;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public LocalDate getReturnedOn() {
        return returnedOn;
    }

    public BigDecimal getFineCharged() {
        return fineCharged;
    }
}
