package shop.refactored;

import java.math.BigDecimal;
import java.util.List;

/** Same four customers as the legacy main(), so the output can be compared. */
public class Demo {

    public static void main(String[] args) {
        // Composition root: the only place that names concrete classes.
        var orders = new InMemoryOrderRepository();
        var service = new CheckoutService(
                new PriceCalculator(),
                List.of(new CreditCardPayment(), new PayPalPayment()),
                orders,
                new ConsoleEmailSender());

        attempt("Ada  ", () -> service.checkout(new CheckoutRequest(CustomerTier.REGULAR, new BigDecimal("100"), "CREDIT_CARD", "4111111111111111", "ada@example.com")));
        attempt("Grace", () -> service.checkout(new CheckoutRequest(CustomerTier.VIP, new BigDecimal("250"), "PAYPAL", "grace@paypal.com", "grace@example.com")));
        attempt("Linus", () -> service.checkout(new CheckoutRequest(CustomerTier.REGULAR, new BigDecimal("100"), "CREDIT_CARD", "1234", "linus@example.com")));
        attempt("Ken  ", () -> service.checkout(new CheckoutRequest(CustomerTier.PREMIUM, new BigDecimal("50"), "PAYPAL", "ken@paypal.com", "not-an-email")));
        System.out.println("Orders stored: " + orders.findAll());
    }

    private static void attempt(String who, java.util.function.Supplier<Order> action) {
        try {
            System.out.println(who + " -> " + action.get());
        } catch (CheckoutException e) {
            System.out.println(who + " -> REJECTED (" + e.getClass().getSimpleName() + "): " + e.getMessage());
        }
    }
}
