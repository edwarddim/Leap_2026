package shop.refactored;

public class ConsoleEmailSender implements EmailSender {

    public void send(String to, String message) {
        try {
            Thread.sleep(100); // slow SMTP server
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // never swallow an interrupt
            return;
        }
        System.out.println("[EMAIL] " + to + ": " + message);
    }
}
