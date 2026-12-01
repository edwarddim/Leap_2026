package shop.refactored;

import java.math.BigDecimal;

/** Typed tiers: a typo is now a compile error, and each rate has a name. */
public enum CustomerTier {
    REGULAR("0.00"),
    PREMIUM("0.10"),
    VIP("0.20");

    private final BigDecimal discountRate;

    CustomerTier(String discountRate) {
        this.discountRate = new BigDecimal(discountRate);
    }

    public BigDecimal discountRate() {
        return discountRate;
    }
}
