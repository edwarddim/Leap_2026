package shop.refactored;

/** Base of all checkout failures. Callers catch what they can handle; nothing returns -1. */
public abstract class CheckoutException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    protected CheckoutException(String message) {
        super(message);
    }
}
