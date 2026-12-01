package shop.refactored;

public class InvalidOrderException extends CheckoutException {

    private static final long serialVersionUID = 1L;

    public InvalidOrderException(String message) {
        super(message);
    }
}
