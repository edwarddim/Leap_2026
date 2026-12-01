package shop.refactored;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Single responsibility: work out what the customer pays. */
public class PriceCalculator {

    private static final BigDecimal TAX_RATE = new BigDecimal("0.08");

    public BigDecimal total(CustomerTier tier, BigDecimal amount) {
        BigDecimal discounted = amount.subtract(amount.multiply(tier.discountRate()));
        BigDecimal withTax = discounted.add(discounted.multiply(TAX_RATE));
        return withTax.setScale(2, RoundingMode.HALF_UP);
    }
}
