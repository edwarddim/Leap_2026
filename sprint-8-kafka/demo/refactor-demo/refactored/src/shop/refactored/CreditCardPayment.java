package shop.refactored;

import java.math.BigDecimal;

public class CreditCardPayment implements PaymentMethod {

    public String name() {
        return "CREDIT_CARD";
    }

    public void charge(String cardNumber, BigDecimal amount) {
        if (!cardNumber.matches("\\d{16}")) {
            throw new PaymentDeclinedException("card number must be 16 digits");
        }
        String masked = "************" + cardNumber.substring(12); // never log the full number
        System.out.println("Charging card " + masked + " $" + amount);
    }
}
