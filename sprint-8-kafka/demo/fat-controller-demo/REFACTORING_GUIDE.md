# Refactoring Guide: Fat Controller → Skinny Controller, Service, Rich Models

`LibraryController` is about 300 lines and does everything. This guide goes through what is in it,
where each piece of logic should live, and the order in which to move it so that the app keeps working.

> **Answer key:** [`../fat-controller-demo-refactored`](../fat-controller-demo-refactored) is the finished
> refactor. Its controller is 70 lines, and its README maps every rule from before to after.

---

## 1. What's wrong with a fat controller?

Read through `borrowBook()` and label each block with the job it is doing. You get **nine different jobs**
in one method:

| # | Responsibility | Example from `borrowBook()` |
|---|---|---|
| 1 | HTTP mapping | `@PostMapping("/loans")`, `@RequestBody` |
| 2 | Input validation | `if (request.memberId() == null ...)` |
| 3 | Loading data | `memberRepository.findById(...)`, `Optional` unwrapping, 404s |
| 4 | **Business rules** | suspended? owes > $10? loan limit? already has the book? copy available? |
| 5 | **Calculations** | due date = today + 14 or 28 days |
| 6 | **State changes** | `book.setAvailableCopies(book.getAvailableCopies() - 1)` |
| 7 | Persistence and transactions | three `save()` calls, with **no** `@Transactional` |
| 8 | Side effects | `System.out.println("EMAIL to ...")` |
| 9 | Response shaping | building a `LinkedHashMap` by hand |

The problems this causes:

- **You can only test a rule through HTTP.** To check "premium members get 28 days" you need Spring, MockMvc,
  a database and seed data. That one rule should be testable with a one-line unit test.
- **Rules get copied, and the copies drift apart.** The fine calculation exists twice (`returnBook()` and
  `getMemberLoans()`), and the copy **forgot the premium grace period**. Bob's history says he owes $0.25 but
  returning the book charges $0.00. See section 7.
- **The rules aren't reusable.** If a Kafka consumer or a nightly batch job needs to "return a book", it can't
  call the controller. It would have to copy the logic a third time.
- **Partial writes.** `returnBook()` saves the loan, then the member, then the book. If the third save fails,
  the loan is closed but the copy never goes back on the shelf. Nothing is rolled back.
- **The entities can't protect themselves.** `Book` lets anyone call `setAvailableCopies(-5)`, and
  `Member.membershipType` is a `String`, so `"PREMUIM"` compiles and quietly gets STANDARD rules.
- **`LocalDate.now()` is hard-coded**, so you can't test "what if this loan is 40 days late?" without waiting
  40 days or changing the seed data.

---

## 2. Where does each piece of logic go?

Three layers, each with one job:

| Layer | Job | Knows about HTTP? | Knows about the DB? |
|---|---|---|---|
| **Controller** | Turn HTTP into a method call, and the result back into HTTP | Yes | No |
| **Service** | Run one use case: load what's needed, ask the domain to do the work, save it, trigger side effects, set the transaction boundary | No | Yes (through repositories) |
| **Domain model** | Hold the business rules and calculations about its **own** data, and refuse invalid state changes | No | No |

To decide where a line of code belongs, ask these questions in order:

1. **Is it about HTTP** (status codes, headers, request and response shapes)? → **Controller** (or a `@RestControllerAdvice`).
2. **Is it a rule or calculation that only needs data the object already has** (plus maybe "today")? → **Domain model**.
3. **Does it need the database, another collaborator, or an external system** (email, Kafka, another API)? → **Service**.
4. **Does it coordinate several objects in one unit of work?** → **Service** (with `@Transactional`).

> A good test of the result: after refactoring, the domain classes should be **testable with plain JUnit**,
> using no Spring, no mocks and no database.

---

## 3. Inventory: every piece of logic in `LibraryController` and where it goes

### `borrowBook()`

| Logic in the fat controller | Moves to | Why |
|---|---|---|
| `memberId`/`bookId` null checks | **Controller**, through `@Valid` + `@NotNull` on `BorrowRequest` | Checking the request's shape is an HTTP concern |
| `findById` + `Optional.isEmpty()` → 404 | **Service** (`orElseThrow(() -> new NotFoundException(...))`) + **advice** maps it to 404 | Loading data needs repositories. The status code is an HTTP concern |
| `if (!member.isActive())` → 403 | **Domain**: `Member.assertCanBorrow(...)` | Uses only the member's own state |
| Fines > $10.00 → 400 | **Domain**: `Member.assertCanBorrow(...)`, with the threshold as a named constant | Same as above. A bare `new BigDecimal("10.00")` is a magic number |
| `maxLoans = PREMIUM ? 10 : 3` | **Domain**: `MembershipType.maxLoans()` (enum) | Each membership type knows its own limits. Removes `String` comparisons |
| `activeLoans.size() >= maxLoans` | **Service** fetches the count, **domain** (`Member.assertCanBorrow(activeLoanCount)`) decides | The count needs a query. The rule doesn't |
| "Already has this book" loop | **Service** (needs the member's active loans from the DB), using a small helper `Loan.isFor(book)` | It's about several loans, not one object. A judgment call, so discuss it with the class |
| `availableCopies <= 0` → 409 | **Domain**: `Book.checkOut()` throws if none are left | The book protects its own stock |
| `book.setAvailableCopies(... - 1)` | **Domain**: `Book.checkOut()` | No more setters for stock |
| Due date = today + 14/28 | **Domain**: `MembershipType.loanPeriodDays()`, used by `Loan.open(member, book, today)` | Pure calculation from domain data |
| Building the `Loan` with four setters | **Domain**: static factory `Loan.open(...)` | A loan is always created valid |
| Three `save()` calls, no transaction | **Service**: `@Transactional` method, a single `loanRepository.save(loan)` | One unit of work. JPA dirty checking saves `book` automatically |
| `System.out.println("EMAIL ...")` | **Service** calls a `NotificationService` interface | A side effect and an external system. Easy to mock in tests |
| `LinkedHashMap` response | **Controller**: `LoanResponse.from(loan)` record | Response shape is HTTP's job. Typed records replace `Map<String, Object>` |
| `LocalDate.now()` | **Service** uses an injected `Clock`, and **domain** methods take `LocalDate today` as a parameter | Makes time testable. Domain methods stay pure |

### `returnBook()`

| Logic | Moves to | Why |
|---|---|---|
| Find loan / 404 | **Service** + advice | as above |
| "Already returned" → 409 | **Domain**: `Loan.close(today)` throws `IllegalStateException`-style domain exception | A loan knows whether it is open |
| Days late, grace period, $0.25/day, $10 cap | **Domain**: `Loan.calculateFine(LocalDate asOf)`, using `MembershipType.gracePeriodDays()` | **Single source of truth** for the fine rule (fixes the duplication bug) |
| `setReturnedOn`, `setFineCharged` | **Domain**: `Loan.close(today)` | Closing a loan is one operation, not two setters |
| Add fine, suspend if > $25 | **Domain**: `Member.chargeFine(fine)` | The member enforces its own suspension rule |
| `availableCopies + 1` | **Domain**: `Book.checkIn()` (throws if already at `totalCopies`) | Stock invariant lives with the book |
| Three saves | **Service**: `@Transactional`, no explicit saves needed | All-or-nothing |
| Late-fine email | **Service** → `NotificationService` | Side effect |
| Response map | **Controller**: `ReturnResponse.from(...)` | HTTP |

### `getMemberLoans()`

| Logic | Moves to | Why |
|---|---|---|
| `existsById` → 404 | **Service** | Data access |
| RETURNED / OVERDUE / ON_LOAN | **Domain**: `Loan.statusOn(LocalDate today)` returning a `LoanStatus` enum | Derived from the loan's own dates |
| Copy-pasted fine calculation | **Domain**: **delete it** and call `Loan.calculateFine(today)` | The duplicate *is* the bug |
| Building rows | **Controller**: `LoanSummaryResponse.from(loan, today)` | HTTP |

### `payFines()`

| Logic | Moves to | Why |
|---|---|---|
| `amount > 0` | **Controller**: `@Positive` on `FinePaymentRequest` (and **domain** guards it again) | Request validation, plus the domain never trusts its callers |
| Can't overpay | **Domain**: `Member.payFines(amount)` | The member's own balance |
| Subtract, reactivate when balance is 0 | **Domain**: `Member.payFines(amount)` returns whether the account was reactivated | Keeps the suspend and reactivate rules together in `Member` |
| Reactivation email | **Service** → `NotificationService` | Side effect |

---

## 4. The target: rich domain models

### `MembershipType` replaces the `String`

```java
public enum MembershipType {
    STANDARD(3, 14, 0),
    PREMIUM(10, 28, 2);

    private final int maxLoans;
    private final int loanPeriodDays;
    private final int gracePeriodDays;
    // constructor + getters
}
```

In `Member`: `@Enumerated(EnumType.STRING) private MembershipType membershipType;`. The column still holds
`"STANDARD"`/`"PREMIUM"`, so the seed data barely changes. **Every `if (type.equals("PREMIUM"))` disappears.**

### `Member` guards its own rules

```java
public class Member {
    static final BigDecimal BORROWING_FINE_LIMIT = new BigDecimal("10.00");
    static final BigDecimal SUSPENSION_THRESHOLD = new BigDecimal("25.00");

    public void assertCanBorrow(int activeLoanCount) {
        if (!active) throw new AccountSuspendedException(id);
        if (outstandingFines.compareTo(BORROWING_FINE_LIMIT) > 0)
            throw new BusinessRuleException("Outstanding fines of $" + outstandingFines + " must be paid before borrowing");
        if (activeLoanCount >= membershipType.maxLoans())
            throw new BusinessRuleException("Loan limit of " + membershipType.maxLoans() + " reached");
    }

    public void chargeFine(BigDecimal fine) {
        outstandingFines = outstandingFines.add(fine);
        if (outstandingFines.compareTo(SUSPENSION_THRESHOLD) > 0) active = false;
    }

    /** @return true if this payment reactivated a suspended account */
    public boolean payFines(BigDecimal amount) { ... }
}
```

The setters for `active` and `outstandingFines` are **removed**. The only way to change them is through methods
that enforce the rules.

### `Book` protects its stock

```java
public void checkOut() {
    if (availableCopies <= 0) throw new UnavailableException("No copies of '" + title + "' are available");
    availableCopies--;
}

public void checkIn() {
    if (availableCopies >= totalCopies) throw new IllegalStateException("All copies are already on the shelf");
    availableCopies++;
}
```

### `Loan` owns the fine rule (once)

```java
public static Loan open(Member member, Book book, LocalDate today) {
    book.checkOut();
    Loan loan = new Loan();
    loan.member = member;
    loan.book = book;
    loan.borrowedOn = today;
    loan.dueDate = today.plusDays(member.getMembershipType().loanPeriodDays());
    return loan;
}

public BigDecimal calculateFine(LocalDate asOf) {
    long daysLate = ChronoUnit.DAYS.between(dueDate, asOf) - member.getMembershipType().gracePeriodDays();
    if (daysLate <= 0) return BigDecimal.ZERO;
    return DAILY_FINE.multiply(BigDecimal.valueOf(daysLate)).min(MAX_FINE);
}

public BigDecimal close(LocalDate today) {
    if (returnedOn != null) throw new ConflictException("Loan " + id + " was already returned");
    BigDecimal fine = calculateFine(today);
    returnedOn = today;
    fineCharged = fine;
    book.checkIn();
    member.chargeFine(fine);
    return fine;
}

public LoanStatus statusOn(LocalDate today) { ... }   // RETURNED / OVERDUE / ON_LOAN
public boolean isFor(Book other) { return book.getId().equals(other.getId()); }
```

Unit tests for these need **no Spring at all**:

```java
@Test
void premiumGracePeriodWaivesFirstTwoDays() {
    Loan loan = Loan.open(premiumMember(), bookWithCopies(1), LocalDate.of(2026, 1, 1)); // due Jan 29
    assertThat(loan.calculateFine(LocalDate.of(2026, 2, 1))).isEqualByComparingTo("0.25"); // 3 days late - 2 grace
}
```

> **JPA note:** JPA still needs a no-arg constructor. Make it `protected` so application code can't use it.

---

## 5. The target: the service layer

The service **coordinates** the work and holds no business rules of its own. It reads like the steps of the use case:

```java
@Service
@Transactional
public class LoanService {

    private final MemberRepository members;
    private final BookRepository books;
    private final LoanRepository loans;
    private final NotificationService notifications;
    private final Clock clock;

    public Loan borrow(Long memberId, Long bookId) {
        Member member = members.findById(memberId).orElseThrow(() -> new NotFoundException("Member", memberId));
        Book book = books.findById(bookId).orElseThrow(() -> new NotFoundException("Book", bookId));

        List<Loan> active = loans.findByMemberIdAndReturnedOnIsNull(memberId);
        member.assertCanBorrow(active.size());
        if (active.stream().anyMatch(l -> l.isFor(book)))
            throw new ConflictException("Member already has this book on loan");

        Loan loan = loans.save(Loan.open(member, book, LocalDate.now(clock)));
        notifications.loanCreated(loan);
        return loan;
    }

    public Loan returnBook(Long loanId) {
        Loan loan = loans.findById(loanId).orElseThrow(() -> new NotFoundException("Loan", loanId));
        BigDecimal fine = loan.close(LocalDate.now(clock));
        if (fine.signum() > 0) notifications.lateFineCharged(loan);
        return loan;   // no save() needed: the entity is managed, and dirty checking flushes it on commit
    }
}
```

Plus a `MemberService` with `getLoans(memberId)` and `payFines(memberId, amount)`.

Supporting pieces to add:

| New class | Purpose |
|---|---|
| `NotificationService` (interface) + `ConsoleNotificationService` | Replaces `System.out.println`. Can later be email or Kafka without touching the service |
| `@Bean Clock clock() { return Clock.systemDefaultZone(); }` | Lets tests pin "today" |
| `NotFoundException`, `BusinessRuleException`, `AccountSuspendedException`, `ConflictException` / `UnavailableException` | Domain and service failures in the language of the business, not HTTP |

> **Check the order of the rules.** The fat controller checks: member exists → book exists → suspended →
> fines → limit → duplicate → availability. The refactored code must check in the **same order**, or a request
> that breaks two rules (Carol borrowing an unavailable book, for example) will return a different error.
> The characterization tests catch this.

---

## 6. The target: a skinny controller

```java
@RestController
@RequestMapping("/api")
public class LibraryController {

    private final LoanService loanService;
    private final MemberService memberService;

    @PostMapping("/loans")
    public ResponseEntity<LoanResponse> borrow(@Valid @RequestBody BorrowRequest request) {
        Loan loan = loanService.borrow(request.memberId(), request.bookId());
        return ResponseEntity.status(HttpStatus.CREATED).body(LoanResponse.from(loan));
    }

    @PostMapping("/loans/{loanId}/return")
    public ReturnResponse returnBook(@PathVariable Long loanId) {
        return ReturnResponse.from(loanService.returnBook(loanId));
    }
    // ...two more methods, each two or three lines
}
```

All the `if (...) return ResponseEntity.status(...)` blocks become **one** class:

```java
@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(NotFoundException.class)
    ResponseEntity<Map<String, String>> notFound(NotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
    }
    // BusinessRuleException → 400, AccountSuspendedException → 403, ConflictException → 409,
    // MethodArgumentNotValidException → 400
}
```

Keeping the `{"error": "..."}` body means the API contract doesn't change for clients.

### What *stays* in the controller

A skinny controller isn't an empty one. These belong there:

- Routes, HTTP verbs, path variables and request bodies
- Request validation annotations (`@Valid`, `@NotNull`, `@Positive`). Needs `spring-boot-starter-validation`
- Choosing the success status code (`201 Created` vs `200 OK`)
- Mapping domain objects to response DTOs (or calling a mapper that does)

**Never return JPA entities directly** from the controller. Response records decouple the API from the table design.

---

## 7. The bug this refactor finds

`getMemberLoans()` has a copy of the fine calculation from `returnBook()`, but the copy is missing the PREMIUM
grace period:

```
GET  /api/members/2/loans        → Bob: "estimatedFine": 0.25
POST /api/loans/3/return         → Bob: "fineCharged":   0.00
```

The test `knownBug_loanHistoryIgnoresPremiumGracePeriod` records this behaviour **on purpose**. When both
endpoints call `Loan.calculateFine(today)`, that test **fails**. That's the right result: there is now only one
fine rule, so the two endpoints can't disagree. Update the expected value to `0` and rename the test.

> Teaching point: characterization tests record what the code *does*, not what it *should* do. When the refactor
> changes behaviour, stop and decide whether it was a bug fix (update the test) or a regression (fix the code).

---

## 8. Suggested refactoring order (live demo)

Run `./mvnw test` after **every** step. All tests should stay green, except the one intended failure in step 6.

1. **Read and label.** Go through `borrowBook()` with the class and label each block with a number from the
   table in section 1.
2. **Introduce `MembershipType`.** Replace the `String` and the `equals("PREMIUM")` checks. This is a small,
   safe change that shows quick value.
3. **Make `Book` rich.** Add `checkOut()` / `checkIn()` and remove `setAvailableCopies` from the controller.
4. **Make `Member` rich.** Add `assertCanBorrow`, `chargeFine` and `payFines`, plus the exception classes.
   The controller catches them for now.
5. **Make `Loan` rich.** Add `open`, `calculateFine`, `close` and `statusOn`. Write the first **plain JUnit** tests here.
6. **Delete the duplicate fine calculation.** `getMemberLoans()` now calls `loan.calculateFine(today)`.
   The known-bug test fails as expected (section 7).
7. **Extract `LoanService` and `MemberService`.** Move the repositories out of the controller, then add
   `@Transactional`, `Clock` and `NotificationService`.
8. **Add `@RestControllerAdvice`.** Delete every `try/catch` and `if → ResponseEntity.status(...)` from the controller.
9. **Replace the `Map` responses with records**, and add `@Valid` to the requests.
10. **Compare.** The controller goes from about 300 lines to about 40. Count how many classes you can now unit
    test without Spring.

---

## 9. Common mistakes to watch for

- **The "fat service".** Copying all 300 lines from the controller into `LoanService` unchanged doesn't help.
  The `if` statements about a member's own state still belong *in* `Member`. If your service is full of
  `getX()` / `setX()` calls on one object, move that logic into the object.
- **Repositories inside entities.** Domain models must not call repositories or send emails. If a rule needs
  the database, the service fetches the data and passes it in (like `assertCanBorrow(activeLoanCount)`).
- **HTTP leaking into the domain.** Don't throw `ResponseStatusException` from `Member` or `LoanService`.
  Throw domain exceptions and let the advice translate them.
- **Hidden `LocalDate.now()`.** Pass `today` into domain methods. Only the service reads the `Clock`.
- **Forgetting `@Transactional`.** Without it, JPA dirty checking won't flush the changes to `Book` and `Member`,
  and the "no explicit save" code quietly stops persisting them.

---

## 10. Discussion questions

1. "Already has this book on loan" went to the service, but "loan limit reached" went to the domain. Why? Could
   you design it so both live in the domain? (Hint: what if `Member` had a `List<Loan> loans` collection?)
2. Who should own the fine policy: `Loan`, `MembershipType`, or a separate `FinePolicy` class? What changes if
   the library adds a "STUDENT" tier with half-price fines?
3. A Kafka consumer now needs to process "book returned" events from self-service kiosks. How much code can it
   reuse after the refactor, and how much could it reuse before?
4. Which of the 16 characterization tests could now be rewritten as fast unit tests on the domain classes?
