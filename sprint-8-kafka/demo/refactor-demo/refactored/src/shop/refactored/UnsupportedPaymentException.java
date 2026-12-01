package shop.refactored;

public class UnsupportedPaymentException extends CheckoutException {

    private static final long serialVersionUID = 1L;

    public UnsupportedPaymentException(String message) {
        super(message);
    }
}
