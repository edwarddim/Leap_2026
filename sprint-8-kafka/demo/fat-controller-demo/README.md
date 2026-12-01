# Fat Controller Demo: Library Lending API

A small Spring Boot 4.1 API that works, but puts **all** of its logic in one class:
[`LibraryController`](src/main/java/com/leap/library/controller/LibraryController.java).

This is the "before" state for the refactoring demo. The target is
**a skinny controller, a service layer and rich domain models**.
[REFACTORING_GUIDE.md](REFACTORING_GUIDE.md) explains which logic moves where and why.
The finished result (answer key) is in [`../fat-controller-demo-refactored`](../fat-controller-demo-refactored).

## Run it

Java 21+. No database to install, because it uses in-memory H2 that is re-seeded on every start.

```bash
./mvnw spring-boot:run      # Windows: mvnw.cmd spring-boot:run
./mvnw test                 # 16 characterization tests, all should pass
```

The app runs on **port 8085** to avoid the usual 8080 clash.

## Seed data

| id | Member | Type | State |
|---|---|---|---|
| 1 | Alice | STANDARD | 2 of 3 loans out, *Effective Java* is 6 days overdue |
| 2 | Bob | PREMIUM | *Domain-Driven Design* is 1 day overdue, inside his 2-day grace period |
| 3 | Carol | STANDARD | owes $12.50, blocked from borrowing (limit is $10) |
| 4 | Dan | STANDARD | owes $30.00, account suspended |

| id | Book | Available / total |
|---|---|---|
| 1 | Clean Code | 2 / 2 |
| 2 | Refactoring | 1 / 1 |
| 3 | Domain-Driven Design | 0 / 1 |
| 4 | The Pragmatic Programmer | 2 / 3 |
| 5 | Effective Java | 1 / 2 |

## Endpoints

| Method | Path | Body |
|---|---|---|
| POST | `/api/loans` | `{"memberId": 1, "bookId": 1}` |
| POST | `/api/loans/{loanId}/return` | none |
| GET | `/api/members/{memberId}/loans` | none |
| POST | `/api/members/{memberId}/fines/payments` | `{"amount": 30.00}` |

## Try it (Git Bash / curl)

```bash
# Alice borrows Clean Code (her 3rd loan) -> 201, due in 14 days
curl -s -X POST localhost:8085/api/loans -H "Content-Type: application/json" -d '{"memberId":1,"bookId":1}'

# Alice tries a 4th book -> 400 "Loan limit of 3 reached"
curl -s -X POST localhost:8085/api/loans -H "Content-Type: application/json" -d '{"memberId":1,"bookId":2}'

# Dan is suspended -> 403
curl -s -X POST localhost:8085/api/loans -H "Content-Type: application/json" -d '{"memberId":4,"bookId":1}'

# Alice's history: Effective Java is OVERDUE, estimated fine $1.50
curl -s localhost:8085/api/members/1/loans

# Bob's history says he owes $0.25 ...
curl -s localhost:8085/api/members/2/loans
# ... but returning the book charges him $0.00 (loan 3). Which one is right?
curl -s -X POST localhost:8085/api/loans/3/return

# Dan pays everything off -> account reactivated
curl -s -X POST localhost:8085/api/members/4/fines/payments -H "Content-Type: application/json" -d '{"amount":30.00}'
```

"Emails" are printed to the console.
