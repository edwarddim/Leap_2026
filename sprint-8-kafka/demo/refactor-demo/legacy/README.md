# One-Hour Refactoring Kata: CheckoutProcessor

`src/shop/legacy/CheckoutProcessor.java` (~90 lines) works, but it is hard to
change, unsafe under load, and fails in confusing ways. Refactor it.

    ./run.sh demo   # four sample checkouts
    ./run.sh test   # 7 characterization tests; keep them green

Requires JDK 17+. No libraries.

1. (10 min) List every problem you see. Tag each: SRP, OCP, LSP, ISP, DIP,
   EXTENSIBILITY, SCALABILITY, ERROR-HANDLING.
2. (30 min) Refactor in small steps, running the tests after each:
   - pull pricing into its own class; use BigDecimal and an enum for tiers
   - replace the payment if/else with a PaymentMethod interface
   - inject the order store and email sender through the constructor
   - replace -1 with exceptions; validate input up front
   - shrink the Notifier interface to what it can really do
3. (5 min) Fix the two KNOWN_BUG tests: change each to expect the right
   behavior, then make it pass.
4. Bonus: add a GIFT_CARD payment without editing your checkout service.
