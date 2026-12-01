package shop.refactored;

import java.math.BigDecimal;

/** Open for extension: a new payment type is a new class, not a new else-if. */
public interface PaymentMethod {

    String name();

    /** @throws PaymentDeclinedException if the charge is refused */
    void charge(String paymentInfo, BigDecimal amount);
}
