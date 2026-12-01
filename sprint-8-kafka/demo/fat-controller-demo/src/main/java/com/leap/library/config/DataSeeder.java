package com.leap.library.config;

import com.leap.library.model.Book;
import com.leap.library.model.Loan;
import com.leap.library.model.Member;
import com.leap.library.repository.BookRepository;
import com.leap.library.repository.LoanRepository;
import com.leap.library.repository.MemberRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Seeds the in-memory database on startup. Dates are relative to "today",
 * so the overdue scenarios work whenever you run the demo.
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
    public void run(String... args) {
        Member alice = member("Alice Chen", "alice@example.com", "STANDARD", true, "0.00");
        Member bob = member("Bob Okafor", "bob@example.com", "PREMIUM", true, "0.00");
        member("Carol Diaz", "carol@example.com", "STANDARD", true, "12.50");
        member("Dan Smith", "dan@example.com", "STANDARD", false, "30.00");

        book("Clean Code", "Robert C. Martin", "9780132350884", 2, 2);
        book("Refactoring", "Martin Fowler", "9780134757599", 1, 1);
        Book ddd = book("Domain-Driven Design", "Eric Evans", "9780321125217", 1, 0);
        Book pragmatic = book("The Pragmatic Programmer", "Hunt & Thomas", "9780135957059", 3, 2);
        Book effectiveJava = book("Effective Java", "Joshua Bloch", "9780134685991", 2, 1);

        LocalDate today = LocalDate.now();
        loan(alice, pragmatic, today.minusDays(3), today.plusDays(11));       // on time
        loan(alice, effectiveJava, today.minusDays(20), today.minusDays(6));  // 6 days late
        loan(bob, ddd, today.minusDays(29), today.minusDays(1));              // 1 day late, in grace period
    }

    private Member member(String name, String email, String type, boolean active, String fines) {
        Member m = new Member();
        m.setName(name);
        m.setEmail(email);
        m.setMembershipType(type);
        m.setActive(active);
        m.setOutstandingFines(new BigDecimal(fines));
        return memberRepository.save(m);
    }

    private Book book(String title, String author, String isbn, int total, int available) {
        Book b = new Book();
        b.setTitle(title);
        b.setAuthor(author);
        b.setIsbn(isbn);
        b.setTotalCopies(total);
        b.setAvailableCopies(available);
        return bookRepository.save(b);
    }

    private void loan(Member member, Book book, LocalDate borrowedOn, LocalDate dueDate) {
        Loan l = new Loan();
        l.setMember(member);
        l.setBook(book);
        l.setBorrowedOn(borrowedOn);
        l.setDueDate(dueDate);
        loanRepository.save(l);
    }
}
