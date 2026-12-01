package shop.legacy;

import java.util.ArrayList;
import java.util.List;

interface Notifier {
    void sendEmail(String to, String message);
    void sendSms(String phone, String message);
}

class EmailNotifier implements Notifier {

    public void sendEmail(String to, String message) {
        try {
            Thread.sleep(100); // slow SMTP server
        } catch (InterruptedException e) {
        }
        if (!to.contains("@")) {
            throw new RuntimeException("Bad address: " + to);
        }
        System.out.println("[EMAIL] " + to + ": " + message);
    }

    public void sendSms(String phone, String message) {
        throw new UnsupportedOperationException("We don't do SMS");
    }
}

public class CheckoutProcessor {

    public static List<String> orders = new ArrayList<>();
    public static int nextId = 1;

    private Notifier notifier = new EmailNotifier();

    // Returns the total charged, or -1 if anything went wrong.
    public synchronized double checkout(String customerType, double amount,
                                        String paymentType, String paymentInfo, String email) {
        try {
            double discount = 0;
            if (customerType.equals("PREMIUM")) {
                discount = 0.10;
            } else if (customerType.equals("VIP")) {
                discount = 0.20;
            }
            double total = (amount - amount * discount) * 1.08;
            total = Math.round(total * 100) / 100.0;

            if (paymentType.equals("CREDIT_CARD")) {
                if (paymentInfo.length() != 16) return -1;
                System.out.println("Charging card " + paymentInfo + " $" + total);
            } else if (paymentType.equals("PAYPAL")) {
                if (!paymentInfo.contains("@")) return -1;
                System.out.println("Charging PayPal " + paymentInfo + " $" + total);
            } else {
                return -1;
            }

            int id = nextId++;
            orders.add(id + "," + email + "," + total);
            notifier.sendEmail(email, "Order " + id + " confirmed: $" + total);
            return total;
        } catch (Exception e) {
            return -1;
        }
    }

    public static void main(String[] args) {
        CheckoutProcessor p = new CheckoutProcessor();
        System.out.println("Ada   -> " + p.checkout("REGULAR", 100, "CREDIT_CARD", "4111111111111111", "ada@example.com"));
        System.out.println("Grace -> " + p.checkout("VIP", 250, "PAYPAL", "grace@paypal.com", "grace@example.com"));
        System.out.println("Linus -> " + p.checkout("REGULAR", 100, "CREDIT_CARD", "1234", "linus@example.com"));
        System.out.println("Ken   -> " + p.checkout("PREMIUM", 50, "PAYPAL", "ken@paypal.com", "not-an-email"));
        System.out.println("Orders stored: " + orders);
    }
}
