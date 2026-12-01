package shop.refactored;

/** Small interface: implementers only promise what they can actually do (ISP, LSP). */
public interface EmailSender {
    void send(String to, String message);
}
