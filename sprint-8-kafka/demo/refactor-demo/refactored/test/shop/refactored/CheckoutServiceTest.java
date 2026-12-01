package shop.refactored;

import java.io.OutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

public class CheckoutServiceTest {

    // ---------------------------------------------- same totals as legacy

    static void regularCustomer_paysTax() {
        assertMoney("108.00", service().checkout(req(CustomerTier.REGULAR, "100", "CREDIT_CARD", "4111111111111111")).total());
    }

    static void premiumCustomer_gets10Percent() {
        assertMoney("97.20", service().checkout(req(CustomerTier.PREMIUM, "100", "PAYPAL", "p@paypal.com")).total());
    }

    static void vipCustomer_gets20Percent() {
        assertMoney("216.00", service().checkout(req(CustomerTier.VIP, "250", "PAYPAL", "v@paypal.com")).total());
    }

    // ---------------------------------------------- typed errors instead of -1

    static void badCardNumber_isDeclined() {
        expect(PaymentDeclinedException.class, () -> service().checkout(req(CustomerTier.REGULAR, "100", "CREDIT_CARD", "1234")));
    }

    static void unknownPaymentType_isUnsupported() {
        expect(UnsupportedPaymentException.class, () -> service().checkout(req(CustomerTier.REGULAR, "100", "BITCOIN", "x")));
    }

    static void FIXED_negativeAmount_isRejected() {
        expect(InvalidOrderException.class, () -> req(CustomerTier.REGULAR, "-50", "PAYPAL", "a@paypal.com"));
    }

    static void FIXED_invalidEmail_isRejectedBeforeCharging() {
        expect(InvalidOrderException.class, () -> new CheckoutRequest(
                CustomerTier.REGULAR, new BigDecimal("100"), "PAYPAL", "a@paypal.com", "not-an-email"));
    }

    static void FIXED_emailOutage_doesNotFailAPaidOrder() {
        var orders = new InMemoryOrderRepository();
        var service = new CheckoutService(new PriceCalculator(), payments(), orders,
                (to, msg) -> { throw new IllegalStateException("SMTP down"); });
        service.checkout(req(CustomerTier.REGULAR, "100", "PAYPAL", "a@paypal.com"));
        assertTrue(orders.findAll().size() == 1, "order should be saved");
    }

    // ---------------------------------------------- extensibility

    static void newPaymentMethod_pluggedInWithoutEditingCheckoutService() {
        AtomicInteger charges = new AtomicInteger();
        PaymentMethod giftCard = new PaymentMethod() {
            public String name() { return "GIFT_CARD"; }
            public void charge(String info, BigDecimal amount) { charges.incrementAndGet(); }
        };
        var service = new CheckoutService(new PriceCalculator(), List.of(giftCard),
                new InMemoryOrderRepository(), (to, msg) -> { });
        service.checkout(req(CustomerTier.REGULAR, "10", "GIFT_CARD", "GIFT-1"));
        assertTrue(charges.get() == 1, "gift card should be charged once");
    }

    // ---------------------------------------------- scalability

    static void concurrentCheckouts_getUniqueIds() throws Exception {
        var orders = new InMemoryOrderRepository();
        var service = new CheckoutService(new PriceCalculator(), payments(), orders, (to, msg) -> { });
        ExecutorService pool = Executors.newFixedThreadPool(16);
        List<Future<Order>> futures = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            futures.add(pool.submit(() -> service.checkout(req(CustomerTier.REGULAR, "10", "PAYPAL", "a@paypal.com"))));
        }
        Set<Integer> ids = ConcurrentHashMap.newKeySet();
        for (Future<Order> f : futures) ids.add(f.get().id());
        pool.shutdown();
        assertTrue(ids.size() == 200, "expected 200 unique ids, got " + ids.size());
        assertTrue(orders.findAll().size() == 200, "expected 200 stored orders");
    }

    // ---------------------------------------------- helpers

    static List<PaymentMethod> payments() {
        return List.of(new CreditCardPayment(), new PayPalPayment());
    }

    static CheckoutService service() {
        return new CheckoutService(new PriceCalculator(), payments(), new InMemoryOrderRepository(), (to, msg) -> { });
    }

    static CheckoutRequest req(CustomerTier tier, String amount, String method, String info) {
        return new CheckoutRequest(tier, new BigDecimal(amount), method, info, "customer@example.com");
    }

    static void assertMoney(String expected, BigDecimal actual) {
        if (new BigDecimal(expected).compareTo(actual) != 0)
            throw new AssertionError("expected " + expected + " but was " + actual);
    }

    static void assertTrue(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    interface Action { void run() throws Exception; }

    static void expect(Class<? extends CheckoutException> type, Action action) {
        try {
            action.run();
        } catch (Exception e) {
            if (type.isInstance(e)) return;
            throw new AssertionError("expected " + type.getSimpleName() + " but got " + e);
        }
        throw new AssertionError("expected " + type.getSimpleName() + " but nothing was thrown");
    }

    public static void main(String[] args) throws Exception {
        Logger.getLogger("").setLevel(Level.OFF);
        Object[][] tests = {
            {"regularCustomer_paysTax", (Action) CheckoutServiceTest::regularCustomer_paysTax},
            {"premiumCustomer_gets10Percent", (Action) CheckoutServiceTest::premiumCustomer_gets10Percent},
            {"vipCustomer_gets20Percent", (Action) CheckoutServiceTest::vipCustomer_gets20Percent},
            {"badCardNumber_isDeclined", (Action) CheckoutServiceTest::badCardNumber_isDeclined},
            {"unknownPaymentType_isUnsupported", (Action) CheckoutServiceTest::unknownPaymentType_isUnsupported},
            {"FIXED_negativeAmount_isRejected", (Action) CheckoutServiceTest::FIXED_negativeAmount_isRejected},
            {"FIXED_invalidEmail_isRejectedBeforeCharging", (Action) CheckoutServiceTest::FIXED_invalidEmail_isRejectedBeforeCharging},
            {"FIXED_emailOutage_doesNotFailAPaidOrder", (Action) CheckoutServiceTest::FIXED_emailOutage_doesNotFailAPaidOrder},
            {"newPaymentMethod_pluggedInWithoutEditingCheckoutService", (Action) CheckoutServiceTest::newPaymentMethod_pluggedInWithoutEditingCheckoutService},
            {"concurrentCheckouts_getUniqueIds", (Action) CheckoutServiceTest::concurrentCheckouts_getUniqueIds},
        };
        PrintStream realOut = System.out;
        int failed = 0;
        for (Object[] t : tests) {
            try {
                System.setOut(new PrintStream(OutputStream.nullOutputStream()));
                ((Action) t[1]).run();
                System.setOut(realOut);
                System.out.println("  PASS  " + t[0]);
            } catch (Throwable e) {
                System.setOut(realOut);
                failed++;
                System.out.println("  FAIL  " + t[0] + "  ->  " + e);
            }
        }
        System.out.println("\n" + (tests.length - failed) + "/" + tests.length + " passed");
        if (failed > 0) System.exit(1);
    }
}
