package shop.refactored;

import java.math.BigDecimal;

public class PayPalPayment implements PaymentMethod {

    public String name() {
        return "PAYPAL";
    }

    public void charge(String account, BigDecimal amount) {
        if (!account.contains("@")) {
            throw new PaymentDeclinedException("PayPal account must be an email address");
        }
        System.out.println("Charging PayPal " + account + " $" + amount);
    }
}
