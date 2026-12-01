package shop.refactored;

import java.math.BigDecimal;

/** Parameter object. Invalid input is rejected here, before anything is charged. */
public record CheckoutRequest(CustomerTier tier, BigDecimal amount,
                              String paymentMethod, String paymentInfo, String email) {

    public CheckoutRequest {
        if (tier == null) throw new InvalidOrderException("tier is required");
        if (amount == null || amount.signum() <= 0) throw new InvalidOrderException("amount must be positive");
        if (paymentMethod == null || paymentInfo == null) throw new InvalidOrderException("payment is required");
        if (email == null || !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new InvalidOrderException("invalid email: " + email);
        }
    }
}
