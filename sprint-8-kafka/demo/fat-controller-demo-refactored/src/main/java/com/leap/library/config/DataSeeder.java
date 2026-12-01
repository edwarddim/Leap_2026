package com.leap.library.config;

import com.leap.library.model.Book;
import com.leap.library.model.Loan;
import com.leap.library.model.Member;
import com.leap.library.repository.BookRepository;
import com.leap.library.repository.LoanRepository;
import com.leap.library.repository.MemberRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static com.leap.library.model.MembershipType.PREMIUM;
import static com.leap.library.model.MembershipType.STANDARD;

/**
 * Seeds the same data as the fat-controller version, but through domain methods
 * instead of setters. Stock counts and suspensions are worked out by the
 * rules, not typed in by hand, so the seed data can't be inconsistent.
 *
 *  id | member | type     | state
 *  ---+--------+----------+--------------------------------------------------
 *  1  | Alice  | STANDARD | 2 of 3 loans out, one of them 6 days overdue
 *  2  | Bob    | PREMIUM  | 1 loan, 1 day overdue (inside his 2-day grace period)
 *  3  | Carol  | STANDARD | owes $12.50, so she is blocked from borrowing
 *  4  | Dan    | STANDARD | owes $30.00, so his account is suspended
 *
 *  id | book                       | available / total
 *  ---+----------------------------+------------------
 *  1  | Clean Code                 | 2 / 2
 *  2  | Refactoring                | 1 / 1
 *  3  | Domain-Driven Design       | 0 / 1  (Bob has it)
 *  4  | The Pragmatic Programmer   | 2 / 3  (Alice has one)
 *  5  | Effective Java             | 1 / 2  (Alice has one)
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private final MemberRepository memberRepository;
    private final BookRepository bookRepository;
    private final LoanRepository loanRepository;

    public DataSeeder(MemberRepository memberRepository,
                      BookRepository bookRepository,
                      LoanRepository loanRepository) {
        this.memberRepository = memberRepository;
        this.bookRepository = bookRepository;
        this.loanRepository = loanRepository;
    }

    @Override
    @Transactional // so Loan.open()'s change to the book's stock is saved
    public void run(String... args) {
        Member alice = memberRepository.save(new Member("Alice Chen", "alice@example.com", STANDARD));
        Member bob = memberRepository.save(new Member("Bob Okafor", "bob@example.com", PREMIUM));
        Member carol = memberRepository.save(new Member("Carol Diaz", "carol@example.com", STANDARD));
        Member dan = memberRepository.save(new Member("Dan Smith", "dan@example.com", STANDARD));

        carol.chargeFine(new BigDecimal("12.50"));
        dan.chargeFine(new BigDecimal("30.00"));   // over $25, so the rule suspends him

        bookRepository.save(new Book("Clean Code", "Robert C. Martin", "9780132350884", 2));
        bookRepository.save(new Book("Refactoring", "Martin Fowler", "9780134757599", 1));
        Book ddd = bookRepository.save(new Book("Domain-Driven Design", "Eric Evans", "9780321125217", 1));
        Book pragmatic = bookRepository.save(new Book("The Pragmatic Programmer", "Hunt & Thomas", "9780135957059", 3));
        Book effectiveJava = bookRepository.save(new Book("Effective Java", "Joshua Bloch", "9780134685991", 2));

        // Loans opened in the past, so the due dates land where the demo needs them
        LocalDate today = LocalDate.now();
        loanRepository.save(Loan.open(alice, pragmatic, today.minusDays(3)));      // due in 11 days
        loanRepository.save(Loan.open(alice, effectiveJava, today.minusDays(20))); // 6 days late
        loanRepository.save(Loan.open(bob, ddd, today.minusDays(29)));             // 1 day late, in grace period
    }
}
