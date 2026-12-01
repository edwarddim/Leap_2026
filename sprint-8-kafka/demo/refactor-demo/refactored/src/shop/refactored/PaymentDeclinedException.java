package shop.refactored;

public class PaymentDeclinedException extends CheckoutException {

    private static final long serialVersionUID = 1L;

    public PaymentDeclinedException(String message) {
        super(message);
    }
}
