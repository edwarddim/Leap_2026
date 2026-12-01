package com.leap.library.controller;

import com.leap.library.model.Book;
import com.leap.library.model.Loan;
import com.leap.library.model.Member;
import com.leap.library.repository.BookRepository;
import com.leap.library.repository.LoanRepository;
import com.leap.library.repository.MemberRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * THE FAT CONTROLLER.
 *
 * This one class does everything: HTTP handling, input validation, business rules,
 * fine calculation, data access, stock management, notifications and response mapping.
 *
 * It works, and the characterization tests in LibraryControllerTest prove it.
 * The goal of the demo is to keep those tests green while moving the logic
 * into a service layer and rich domain models. See REFACTORING_GUIDE.md.
 */
@RestController
@RequestMapping("/api")
public class LibraryController {

    // The controller talks straight to the database through three repositories.
    private final MemberRepository memberRepository;
    private final BookRepository bookRepository;
    private final LoanRepository loanRepository;

    public LibraryController(MemberRepository memberRepository,
                             BookRepository bookRepository,
                             LoanRepository loanRepository) {
        this.memberRepository = memberRepository;
        this.bookRepository = bookRepository;
        this.loanRepository = loanRepository;
    }

    public record BorrowRequest(Long memberId, Long bookId) {
    }

    public record FinePaymentRequest(BigDecimal amount) {
    }

    // =====================================================================
    // POST /api/loans  -> borrow a book
    // =====================================================================
    @PostMapping("/loans")
    public ResponseEntity<?> borrowBook(@RequestBody BorrowRequest request) {

        // --- input validation ---
        if (request.memberId() == null || request.bookId() == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "memberId and bookId are required"));
        }

        // --- loading data ---
        Optional<Member> memberOpt = memberRepository.findById(request.memberId());
        if (memberOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Member " + request.memberId() + " not found"));
        }
        Member member = memberOpt.get();

        Optional<Book> bookOpt = bookRepository.findById(request.bookId());
        if (bookOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Book " + request.bookId() + " not found"));
        }
        Book book = bookOpt.get();

        // --- business rule: suspended members cannot borrow ---
        if (!member.isActive()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Member account is suspended"));
        }

        // --- business rule: members owing more than $10.00 cannot borrow ---
        if (member.getOutstandingFines().compareTo(new BigDecimal("10.00")) > 0) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Outstanding fines of $" + member.getOutstandingFines()
                            + " must be paid before borrowing"));
        }

        // --- business rule: loan limit depends on membership type ---
        List<Loan> activeLoans = loanRepository.findByMemberIdAndReturnedOnIsNull(member.getId());
        int maxLoans;
        if (member.getMembershipType().equals("PREMIUM")) {
            maxLoans = 10;
        } else {
            maxLoans = 3;
        }
        if (activeLoans.size() >= maxLoans) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Loan limit of " + maxLoans + " reached"));
        }

        // --- business rule: you can't borrow a book you already have ---
        for (Loan existing : activeLoans) {
            if (existing.getBook().getId().equals(book.getId())) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Map.of("error", "Member already has this book on loan"));
            }
        }

        // --- business rule: a copy must be available ---
        if (book.getAvailableCopies() <= 0) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "No copies of '" + book.getTitle() + "' are available"));
        }

        // --- business rule: loan period depends on membership type ---
        LocalDate today = LocalDate.now();
        LocalDate dueDate;
        if (member.getMembershipType().equals("PREMIUM")) {
            dueDate = today.plusDays(28);
        } else {
            dueDate = today.plusDays(14);
        }

        // --- state changes + persistence (three writes, no transaction) ---
        book.setAvailableCopies(book.getAvailableCopies() - 1);
        bookRepository.save(book);

        Loan loan = new Loan();
        loan.setMember(member);
        loan.setBook(book);
        loan.setBorrowedOn(today);
        loan.setDueDate(dueDate);
        Loan saved = loanRepository.save(loan);

        // --- notification ---
        System.out.println("EMAIL to " + member.getEmail() + ": You borrowed '"
                + book.getTitle() + "'. Please return it by " + dueDate + ".");

        // --- response mapping ---
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("loanId", saved.getId());
        body.put("memberId", member.getId());
        body.put("bookTitle", book.getTitle());
        body.put("borrowedOn", today.toString());
        body.put("dueDate", dueDate.toString());
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    // =====================================================================
    // POST /api/loans/{loanId}/return  -> return a book
    // =====================================================================
    @PostMapping("/loans/{loanId}/return")
    public ResponseEntity<?> returnBook(@PathVariable Long loanId) {

        Optional<Loan> loanOpt = loanRepository.findById(loanId);
        if (loanOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Loan " + loanId + " not found"));
        }
        Loan loan = loanOpt.get();

        if (loan.getReturnedOn() != null) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Loan " + loanId + " was already returned"));
        }

        Member member = loan.getMember();
        Book book = loan.getBook();
        LocalDate today = LocalDate.now();

        // --- business rule: late fine = $0.25 per day, capped at $10.00 ---
        // --- PREMIUM members get a 2-day grace period ---
        long daysLate = ChronoUnit.DAYS.between(loan.getDueDate(), today);
        if (member.getMembershipType().equals("PREMIUM")) {
            daysLate = daysLate - 2;
        }
        BigDecimal fine = BigDecimal.ZERO;
        if (daysLate > 0) {
            fine = new BigDecimal("0.25").multiply(BigDecimal.valueOf(daysLate));
            if (fine.compareTo(new BigDecimal("10.00")) > 0) {
                fine = new BigDecimal("10.00");
            }
        }

        loan.setReturnedOn(today);
        loan.setFineCharged(fine);
        loanRepository.save(loan);

        // --- business rule: owing more than $25.00 suspends the account ---
        member.setOutstandingFines(member.getOutstandingFines().add(fine));
        if (member.getOutstandingFines().compareTo(new BigDecimal("25.00")) > 0) {
            member.setActive(false);
        }
        memberRepository.save(member);

        book.setAvailableCopies(book.getAvailableCopies() + 1);
        bookRepository.save(book);

        if (fine.compareTo(BigDecimal.ZERO) > 0) {
            System.out.println("EMAIL to " + member.getEmail() + ": '" + book.getTitle()
                    + "' was returned late. A fine of $" + fine + " has been added to your account.");
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("loanId", loan.getId());
        body.put("bookTitle", book.getTitle());
        body.put("returnedOn", today.toString());
        body.put("fineCharged", fine);
        body.put("memberOutstandingFines", member.getOutstandingFines());
        body.put("memberActive", member.isActive());
        return ResponseEntity.ok(body);
    }

    // =====================================================================
    // GET /api/members/{memberId}/loans  -> loan history with status
    // =====================================================================
    @GetMapping("/members/{memberId}/loans")
    public ResponseEntity<?> getMemberLoans(@PathVariable Long memberId) {

        if (!memberRepository.existsById(memberId)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Member " + memberId + " not found"));
        }

        List<Loan> loans = loanRepository.findByMemberIdOrderByBorrowedOnDesc(memberId);
        LocalDate today = LocalDate.now();

        List<Map<String, Object>> result = new ArrayList<>();
        for (Loan loan : loans) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("loanId", loan.getId());
            row.put("bookTitle", loan.getBook().getTitle());
            row.put("borrowedOn", loan.getBorrowedOn().toString());
            row.put("dueDate", loan.getDueDate().toString());

            // --- status calculation ---
            String status;
            if (loan.getReturnedOn() != null) {
                status = "RETURNED";
            } else if (today.isAfter(loan.getDueDate())) {
                status = "OVERDUE";
            } else {
                status = "ON_LOAN";
            }
            row.put("status", status);

            // --- fine calculation, copy-pasted from returnBook() ---
            // (Can you spot what was forgotten when it was copied?)
            if (status.equals("OVERDUE")) {
                long daysLate = ChronoUnit.DAYS.between(loan.getDueDate(), today);
                BigDecimal estimatedFine = new BigDecimal("0.25").multiply(BigDecimal.valueOf(daysLate));
                if (estimatedFine.compareTo(new BigDecimal("10.00")) > 0) {
                    estimatedFine = new BigDecimal("10.00");
                }
                row.put("estimatedFine", estimatedFine);
            } else if (status.equals("RETURNED")) {
                row.put("fineCharged", loan.getFineCharged());
            }

            result.add(row);
        }
        return ResponseEntity.ok(result);
    }

    // =====================================================================
    // POST /api/members/{memberId}/fines/payments  -> pay off fines
    // =====================================================================
    @PostMapping("/members/{memberId}/fines/payments")
    public ResponseEntity<?> payFines(@PathVariable Long memberId,
                                      @RequestBody FinePaymentRequest request) {

        if (request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "amount must be greater than 0"));
        }

        Optional<Member> memberOpt = memberRepository.findById(memberId);
        if (memberOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Member " + memberId + " not found"));
        }
        Member member = memberOpt.get();

        // --- business rule: can't overpay ---
        if (request.amount().compareTo(member.getOutstandingFines()) > 0) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Payment of $" + request.amount()
                            + " exceeds outstanding fines of $" + member.getOutstandingFines()));
        }

        member.setOutstandingFines(member.getOutstandingFines().subtract(request.amount()));

        // --- business rule: a suspended account is reactivated once fines are fully paid ---
        if (!member.isActive() && member.getOutstandingFines().compareTo(BigDecimal.ZERO) == 0) {
            member.setActive(true);
            System.out.println("EMAIL to " + member.getEmail() + ": Your account has been reactivated.");
        }
        memberRepository.save(member);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("memberId", member.getId());
        body.put("amountPaid", request.amount());
        body.put("outstandingFines", member.getOutstandingFines());
        body.put("active", member.isActive());
        return ResponseEntity.ok(body);
    }
}
