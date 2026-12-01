package com.leap.library.model;

/**
 * Replaces the "STANDARD" / "PREMIUM" String. Each tier knows its own rules,
 * so there is no more {@code if (type.equals("PREMIUM"))} anywhere in the code.
 *
 * Adding a STUDENT tier is now one new line here.
 */
public enum MembershipType {

    STANDARD(3, 14, 0),
    PREMIUM(10, 28, 2);

    private final int maxLoans;
    private final int loanPeriodDays;
    private final int gracePeriodDays;

    MembershipType(int maxLoans, int loanPeriodDays, int gracePeriodDays) {
        this.maxLoans = maxLoans;
        this.loanPeriodDays = loanPeriodDays;
        this.gracePeriodDays = gracePeriodDays;
    }

    public int maxLoans() {
        return maxLoans;
    }

    public int loanPeriodDays() {
        return loanPeriodDays;
    }

    public int gracePeriodDays() {
        return gracePeriodDays;
    }
}
