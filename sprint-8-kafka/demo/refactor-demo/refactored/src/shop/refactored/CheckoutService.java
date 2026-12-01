package shop.refactored;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Orchestrates checkout. Every dependency is an interface passed in through
 * the constructor (DIP), so tests and new features can swap any of them.
 */
public class CheckoutService {

    private static final Logger LOG = Logger.getLogger(CheckoutService.class.getName());

    private final PriceCalculator prices;
    private final Map<String, PaymentMethod> paymentMethods;
    private final OrderRepository orders;
    private final EmailSender email;

    public CheckoutService(PriceCalculator prices, List<PaymentMethod> paymentMethods,
                           OrderRepository orders, EmailSender email) {
        this.prices = prices;
        this.paymentMethods = paymentMethods.stream()
                .collect(Collectors.toMap(PaymentMethod::name, Function.identity()));
        this.orders = orders;
        this.email = email;
    }

    public Order checkout(CheckoutRequest request) {
        PaymentMethod payment = paymentMethods.get(request.paymentMethod());
        if (payment == null) {
            throw new UnsupportedPaymentException("unsupported payment method: " + request.paymentMethod());
        }

        var total = prices.total(request.tier(), request.amount());
        payment.charge(request.paymentInfo(), total);          // may throw PaymentDeclinedException
        Order order = orders.save(request.email(), total);

        try {
            email.send(request.email(), "Order " + order.id() + " confirmed: $" + total);
        } catch (RuntimeException e) {
            // The customer has paid and the order exists: a failed email must not undo that.
            LOG.warning("Confirmation email for order " + order.id() + " failed: " + e.getMessage());
        }
        return order;
    }
}
