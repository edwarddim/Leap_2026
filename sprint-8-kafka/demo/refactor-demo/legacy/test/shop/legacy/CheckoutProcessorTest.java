package shop.legacy;

import java.io.OutputStream;
import java.io.PrintStream;

/**
 * Characterization tests: they record what the code does TODAY, bugs included.
 * Keep them green while you refactor. Tests named KNOWN_BUG pin wrong behavior:
 * when you fix the bug, change the test to expect the correct behavior.
 */
public class CheckoutProcessorTest {

    static void regularCustomer_paysTax() {
        assertEquals(108.00, fresh().checkout("REGULAR", 100, "CREDIT_CARD", "4111111111111111", "a@example.com"));
    }

    static void premiumCustomer_gets10Percent() {
        assertEquals(97.20, fresh().checkout("PREMIUM", 100, "PAYPAL", "p@paypal.com", "p@example.com"));
    }

    static void vipCustomer_gets20Percent() {
        assertEquals(216.00, fresh().checkout("VIP", 250, "PAYPAL", "v@paypal.com", "v@example.com"));
    }

    static void badCardNumber_returnsMinus1() {
        assertEquals(-1, fresh().checkout("REGULAR", 100, "CREDIT_CARD", "1234", "a@example.com"));
    }

    static void unknownPaymentType_returnsMinus1() {
        assertEquals(-1, fresh().checkout("REGULAR", 100, "BITCOIN", "x", "a@example.com"));
    }

    static void KNOWN_BUG_emailFailure_returnsMinus1_butOrderWasChargedAndSaved() {
        assertEquals(-1, fresh().checkout("REGULAR", 100, "PAYPAL", "a@paypal.com", "not-an-email"));
        assertEquals(1, CheckoutProcessor.orders.size());
    }

    static void KNOWN_BUG_negativeAmount_isAccepted() {
        assertEquals(-54.00, fresh().checkout("REGULAR", -50, "PAYPAL", "a@paypal.com", "a@example.com"));
    }

    // ------------------------------------------------------------ helpers

    static CheckoutProcessor fresh() {
        CheckoutProcessor.orders.clear(); // global state must be reset by hand
        CheckoutProcessor.nextId = 1;
        return new CheckoutProcessor();
    }

    static void assertEquals(double expected, double actual) {
        if (Math.abs(expected - actual) > 0.0001)
            throw new AssertionError("expected " + expected + " but was " + actual);
    }

    interface Test { void run(); }

    public static void main(String[] args) {
        Object[][] tests = {
            {"regularCustomer_paysTax", (Test) CheckoutProcessorTest::regularCustomer_paysTax},
            {"premiumCustomer_gets10Percent", (Test) CheckoutProcessorTest::premiumCustomer_gets10Percent},
            {"vipCustomer_gets20Percent", (Test) CheckoutProcessorTest::vipCustomer_gets20Percent},
            {"badCardNumber_returnsMinus1", (Test) CheckoutProcessorTest::badCardNumber_returnsMinus1},
            {"unknownPaymentType_returnsMinus1", (Test) CheckoutProcessorTest::unknownPaymentType_returnsMinus1},
            {"KNOWN_BUG_emailFailure_returnsMinus1_butOrderWasChargedAndSaved", (Test) CheckoutProcessorTest::KNOWN_BUG_emailFailure_returnsMinus1_butOrderWasChargedAndSaved},
            {"KNOWN_BUG_negativeAmount_isAccepted", (Test) CheckoutProcessorTest::KNOWN_BUG_negativeAmount_isAccepted},
        };
        PrintStream realOut = System.out;
        int failed = 0;
        for (Object[] t : tests) {
            try {
                System.setOut(new PrintStream(OutputStream.nullOutputStream()));
                ((Test) t[1]).run();
                System.setOut(realOut);
                System.out.println("  PASS  " + t[0]);
            } catch (Throwable e) {
                System.setOut(realOut);
                failed++;
                System.out.println("  FAIL  " + t[0] + "  ->  " + e.getMessage());
            }
        }
        System.out.println("\n" + (tests.length - failed) + "/" + tests.length + " passed");
        if (failed > 0) System.exit(1);
    }
}
