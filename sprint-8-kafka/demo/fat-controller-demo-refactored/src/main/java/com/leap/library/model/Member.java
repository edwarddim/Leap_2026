package com.leap.library.model;

import com.leap.library.exception.AccountSuspendedException;
import com.leap.library.exception.BusinessRuleException;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.math.BigDecimal;

/**
 * RICH MODEL: a member enforces its own rules about borrowing, fines and suspension.
 *
 * There are no setters for {@code active} or {@code outstandingFines}. The only way
 * to change them is through methods that apply the rules.
 */
@Entity
public class Member {

    static final BigDecimal BORROWING_FINE_LIMIT = new BigDecimal("10.00");
    static final BigDecimal SUSPENSION_THRESHOLD = new BigDecimal("25.00");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String email;

    @Enumerated(EnumType.STRING)
    private MembershipType membershipType;

    private boolean active;
    private BigDecimal outstandingFines;

    /** For JPA only. */
    protected Member() {
    }

    /** A new member always starts active and owing nothing. */
    public Member(String name, String email, MembershipType membershipType) {
        this.name = name;
        this.email = email;
        this.membershipType = membershipType;
        this.active = true;
        this.outstandingFines = BigDecimal.ZERO;
    }

    /**
     * @param activeLoanCount how many loans the member has out right now.
     *                        The service looks this up, because a member can't query the database.
     */
    public void assertCanBorrow(int activeLoanCount) {
        if (!active) {
            throw new AccountSuspendedException();
        }
        if (outstandingFines.compareTo(BORROWING_FINE_LIMIT) > 0) {
            throw new BusinessRuleException(
                    "Outstanding fines of $" + outstandingFines + " must be paid before borrowing");
        }
        if (activeLoanCount >= membershipType.maxLoans()) {
            throw new BusinessRuleException("Loan limit of " + membershipType.maxLoans() + " reached");
        }
    }

    /** Adds a fine. Owing more than $25.00 suspends the account. */
    public void chargeFine(BigDecimal fine) {
        if (fine.signum() < 0) {
            throw new IllegalArgumentException("A fine cannot be negative");
        }
        outstandingFines = outstandingFines.add(fine);
        if (outstandingFines.compareTo(SUSPENSION_THRESHOLD) > 0) {
            active = false;
        }
    }

    /**
     * Pays off some or all of the member's fines.
     *
     * @return true if this payment cleared the balance and reactivated a suspended account
     */
    public boolean payFines(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessRuleException("amount must be greater than 0");
        }
        if (amount.compareTo(outstandingFines) > 0) {
            throw new BusinessRuleException("Payment of $" + amount
                    + " exceeds outstanding fines of $" + outstandingFines);
        }
        outstandingFines = outstandingFines.subtract(amount);

        if (!active && outstandingFines.signum() == 0) {
            active = true;
            return true;
        }
        return false;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public MembershipType getMembershipType() {
        return membershipType;
    }

    public boolean isActive() {
        return active;
    }

    public BigDecimal getOutstandingFines() {
        return outstandingFines;
    }
}
