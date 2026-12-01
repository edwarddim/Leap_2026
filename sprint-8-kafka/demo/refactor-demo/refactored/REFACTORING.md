# Refactoring Log: `CheckoutProcessor` → `CheckoutService`

This file records how the legacy `CheckoutProcessor` (one ~90-line class) became
the 17 small files in `src/shop/refactored/`. For every step it lists what changed,
which violations it fixes, and how the tests showed that behavior was preserved.

**Ground rule for every step:** the three pricing totals must not change.

| Scenario | Legacy result | Refactored result |
|---|---|---|
| REGULAR, $100, credit card | `108.0` | `108.00` |
| PREMIUM, $100, PayPal | `97.2` | `97.20` |
| VIP, $250, PayPal | `216.0` | `216.00` |

---

## Violation index

Violation numbers match the answer key in the lesson doc. "Step" says which step below fixes it.

| # | Category | Violation in the legacy code | Fixed in step |
|---|---|---|---|
| 1 | SRP | `checkout()` prices, charges, stores and emails, all in one method | 2, 3, 4, 6 |
| 2 | OCP | `if/else` chain on the payment type string | 3 |
| 3 | OCP | `if/else` chain on the customer type string | 1 |
| 4 | LSP | `EmailNotifier.sendSms()` throws `UnsupportedOperationException` | 5 |
| 5 | ISP | `Notifier` forces every implementation to support SMS | 5 |
| 6 | DIP | `new EmailNotifier()` and static `orders` created inside the class | 4, 5, 6 |
| 7 | Extensibility | Strings for types; magic numbers `0.10`, `0.20`, `1.08`; orders stored as CSV strings | 1, 2, 4 |
| 8 | Extensibility | `double` used for money | 2 |
| 9 | Scalability | `public static` list and counter shared by every instance | 4 |
| 10 | Scalability | `synchronized` method holds one global lock during a 100 ms email | 9 |
| 11 | Error handling | `-1` returned for every failure; `catch (Exception)` hides bugs | 7 |
| 12 | Error handling | Email failure after charging returns `-1` (**bug**); negative amounts accepted (**bug**); interrupt swallowed; full card number logged | 3, 5, 8 |

---

## Step 0: Build a safety net

**What:** Before touching production code, `CheckoutProcessorTest` (in the legacy
kit) pins down current behavior: 3 pricing cases, 2 `-1` cases and 2 `KNOWN_BUG`
cases that record wrong behavior on purpose.

**Why:** Refactoring means changing structure without changing behavior. Without
tests, there is no way to know whether a change kept behavior the same.

**Fixes:** nothing yet. It makes every later step safe.

---

## Step 1: Replace tier strings with an enum

**Before**
```java
double discount = 0;
if (customerType.equals("PREMIUM")) discount = 0.10;
else if (customerType.equals("VIP")) discount = 0.20;
```

**After** (`CustomerTier.java`)
```java
public enum CustomerTier {
    REGULAR("0.00"), PREMIUM("0.10"), VIP("0.20");
    ...
    public BigDecimal discountRate() { return discountRate; }
}
```

**Fixes**
- **#3 OCP:** the discount `if/else` chain is gone. Each tier carries its own rate.
- **#7 Extensibility:** `"VIP"` typed as `"Vip"` used to give a silent 0% discount. Now it's a compile error. The rates have names instead of being magic numbers.

**Trade-off to discuss:** adding a tier still means editing the enum. That's
acceptable for a small, stable set. If tiers changed often, a `DiscountPolicy`
interface would be fully open for extension (see the full lesson).

---

## Step 2: Extract pricing into `PriceCalculator` and use `BigDecimal`

**Before**
```java
double total = (amount - amount * discount) * 1.08;
total = Math.round(total * 100) / 100.0;
```

**After** (`PriceCalculator.java`)
```java
private static final BigDecimal TAX_RATE = new BigDecimal("0.08");

public BigDecimal total(CustomerTier tier, BigDecimal amount) {
    BigDecimal discounted = amount.subtract(amount.multiply(tier.discountRate()));
    BigDecimal withTax = discounted.add(discounted.multiply(TAX_RATE));
    return withTax.setScale(2, RoundingMode.HALF_UP);
}
```

**Fixes**
- **#1 SRP:** pricing has its own class and one reason to change: the pricing rules.
- **#7 Extensibility:** the magic `1.08` becomes the named constant `TAX_RATE`.
- **#8 Extensibility:** `BigDecimal` holds exact cents. `double` can't represent values like 0.10 exactly.

**Behavior check:** the totals still round once, at the end, exactly as before, so all three pricing tests stay green.

---

## Step 3: Replace the payment `if/else` with a `PaymentMethod` interface

**Before**
```java
if (paymentType.equals("CREDIT_CARD")) {
    if (paymentInfo.length() != 16) return -1;
    System.out.println("Charging card " + paymentInfo + " $" + total);
} else if (paymentType.equals("PAYPAL")) {
    ...
} else {
    return -1;
}
```

**After** (`PaymentMethod.java`, `CreditCardPayment.java`, `PayPalPayment.java`)
```java
public interface PaymentMethod {
    String name();
    void charge(String paymentInfo, BigDecimal amount); // throws PaymentDeclinedException
}

// in CheckoutService: payment methods kept in a map, looked up by name
PaymentMethod payment = paymentMethods.get(request.paymentMethod());
```

**Fixes**
- **#2 OCP:** a new payment type is a new class passed to the constructor. Existing code isn't edited. `newPaymentMethod_pluggedInWithoutEditingCheckoutService` proves this with a gift card.
- **#1 SRP:** each payment class knows only how to charge its own type.
- **#12 Error handling / security:** `CreditCardPayment` logs `************1111` instead of the full card number.

---

## Step 4: Put order storage behind `OrderRepository`

**Before**
```java
public static List<String> orders = new ArrayList<>();
public static int nextId = 1;
...
int id = nextId++;
orders.add(id + "," + email + "," + total);
```

**After** (`Order.java`, `OrderRepository.java`, `InMemoryOrderRepository.java`)
```java
public record Order(int id, String email, BigDecimal total) { }

public interface OrderRepository {
    Order save(String email, BigDecimal total);
    List<Order> findAll();
}

public class InMemoryOrderRepository implements OrderRepository {
    private final Map<Integer, Order> orders = new ConcurrentHashMap<>();
    private final AtomicInteger nextId = new AtomicInteger(1);
    ...
}
```

**Fixes**
- **#6 DIP:** checkout depends on the `OrderRepository` interface. A database-backed version can replace the in-memory one without changing any other class.
- **#7 Extensibility:** orders are a typed record, not CSV strings parsed with `split(",")`.
- **#9 Scalability:** the public static list and counter are gone. `ConcurrentHashMap` and `AtomicInteger` are thread-safe without a global lock. Tests no longer need to reset global state by hand.

---

## Step 5: Shrink `Notifier` to `EmailSender`

**Before**
```java
interface Notifier {
    void sendEmail(String to, String message);
    void sendSms(String phone, String message);   // EmailNotifier throws here
}
...
try { Thread.sleep(100); } catch (InterruptedException e) { }   // interrupt swallowed
```

**After** (`EmailSender.java`, `ConsoleEmailSender.java`)
```java
public interface EmailSender {
    void send(String to, String message);
}
...
} catch (InterruptedException e) {
    Thread.currentThread().interrupt();   // keep the interrupt flag set
    return;
}
```

**Fixes**
- **#5 ISP:** implementations promise only what they can actually do. If SMS is needed later, it gets its own `SmsSender` interface.
- **#4 LSP:** no implementation throws from a method it inherited, so any `EmailSender` can stand in for another.
- **#6 DIP:** the sender is passed in, not created with `new` inside checkout.
- **#12 Error handling:** an interrupt is no longer swallowed silently, so a thread pool can still shut down cleanly.

---

## Step 6: Create `CheckoutService` with constructor injection

**After** (`CheckoutService.java`, `Demo.java`)
```java
public CheckoutService(PriceCalculator prices, List<PaymentMethod> paymentMethods,
                       OrderRepository orders, EmailSender email) { ... }

// Demo.java: the composition root, the only place that names concrete classes
var service = new CheckoutService(
        new PriceCalculator(),
        List.of(new CreditCardPayment(), new PayPalPayment()),
        new InMemoryOrderRepository(),
        new ConsoleEmailSender());
```

**Fixes**
- **#1 SRP:** `CheckoutService` only coordinates the steps (price, charge, save, notify). Each step's rules live elsewhere.
- **#6 DIP:** every dependency is an interface handed in from outside. Tests pass in fakes, for example an email sender that always fails, in one line.

---

## Step 7: Replace `-1` with typed exceptions

**Before**
```java
// Returns the total charged, or -1 if anything went wrong.
...
} catch (Exception e) {
    return -1;
}
```

**After** (`CheckoutException.java` and 3 subclasses)
```java
public abstract class CheckoutException extends RuntimeException { ... }
public class InvalidOrderException extends CheckoutException { ... }
public class PaymentDeclinedException extends CheckoutException { ... }
public class UnsupportedPaymentException extends CheckoutException { ... }
```
`checkout()` now returns an `Order` and throws one of these on failure. The blanket `catch (Exception)` is gone.

**Fixes**
- **#11 Error handling:** callers can tell a declined card from an unsupported method from bad input, and a caller can't forget to check, the way it could ignore `-1`. Real bugs, such as a `NullPointerException`, are no longer disguised as "order failed".

**Behavior change (intended):** the legacy `-1` tests become `badCardNumber_isDeclined` and `unknownPaymentType_isUnsupported`, which expect the specific exceptions.

---

## Step 8: Validate input first and isolate email failures (bug fixes)

**After** (`CheckoutRequest.java`)
```java
public record CheckoutRequest(CustomerTier tier, BigDecimal amount,
                              String paymentMethod, String paymentInfo, String email) {
    public CheckoutRequest {
        if (amount == null || amount.signum() <= 0) throw new InvalidOrderException("amount must be positive");
        if (email == null || !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))
            throw new InvalidOrderException("invalid email: " + email);
        ...
    }
}
```

and in `CheckoutService`:
```java
try {
    email.send(request.email(), "Order " + order.id() + " confirmed: $" + total);
} catch (RuntimeException e) {
    LOG.warning("Confirmation email for order " + order.id() + " failed: " + e.getMessage());
}
```

**Fixes**
- **#12 Bug: negative amount accepted.** A request with amount -50 can no longer be built. The `KNOWN_BUG` test became `FIXED_negativeAmount_isRejected`.
- **#12 Bug: email failure after charging returned `-1`.** A bad email address is now rejected *before* anything is charged (`FIXED_invalidEmail_isRejectedBeforeCharging`). If the mail server fails *after* a successful charge, the failure is logged and the paid order still succeeds (`FIXED_emailOutage_doesNotFailAPaidOrder`).
- **Extensibility (parameter object):** five positional parameters become one validated record, so adding a field later doesn't break every caller.

---

## Step 9: Remove the global lock

**Before**
```java
public synchronized double checkout(...)   // one customer at a time, including the 100 ms email
```

**After**
```java
public Order checkout(CheckoutRequest request)   // no synchronized
```

**Fixes**
- **#10 Scalability:** the legacy code handled at most ~10 checkouts per second (100 ms email inside one lock). The only shared state left is in `InMemoryOrderRepository`, which is thread-safe on its own (step 4), so the lock is unnecessary. `concurrentCheckouts_getUniqueIds` runs 200 checkouts on 16 threads and checks for 200 unique IDs and 200 stored orders.

**Next step, not done here:** the email is still sent on the request thread. Sending it asynchronously (a thread pool, or a queue or outbox table) would remove its 100 ms from every checkout. The full lesson shows this with an `AsyncEventPublisher`.

---

## Final test results

`./run.sh test` → **10/10 passed**

| Test | Proves |
|---|---|
| `regularCustomer_paysTax` | Behavior preserved: $108.00 |
| `premiumCustomer_gets10Percent` | Behavior preserved: $97.20 |
| `vipCustomer_gets20Percent` | Behavior preserved: $216.00 |
| `badCardNumber_isDeclined` | Step 7: typed error instead of `-1` |
| `unknownPaymentType_isUnsupported` | Step 7: typed error instead of `-1` |
| `FIXED_negativeAmount_isRejected` | Step 8: bug fixed |
| `FIXED_invalidEmail_isRejectedBeforeCharging` | Step 8: bug fixed |
| `FIXED_emailOutage_doesNotFailAPaidOrder` | Step 8: bug fixed |
| `newPaymentMethod_pluggedInWithoutEditingCheckoutService` | Step 3: open for extension |
| `concurrentCheckouts_getUniqueIds` | Steps 4 and 9: thread-safe without a global lock |

## File map

| Legacy | Refactored |
|---|---|
| `CheckoutProcessor.checkout()` (discount block) | `CustomerTier`, `PriceCalculator` |
| `CheckoutProcessor.checkout()` (payment block) | `PaymentMethod`, `CreditCardPayment`, `PayPalPayment` |
| `CheckoutProcessor.orders`, `nextId` | `Order`, `OrderRepository`, `InMemoryOrderRepository` |
| `Notifier`, `EmailNotifier` | `EmailSender`, `ConsoleEmailSender` |
| `checkout(...)` parameters | `CheckoutRequest` |
| `return -1` / `catch (Exception)` | `CheckoutException`, `InvalidOrderException`, `PaymentDeclinedException`, `UnsupportedPaymentException` |
| `CheckoutProcessor` (orchestration) | `CheckoutService` |
| `CheckoutProcessor.main` | `Demo` (composition root) |
