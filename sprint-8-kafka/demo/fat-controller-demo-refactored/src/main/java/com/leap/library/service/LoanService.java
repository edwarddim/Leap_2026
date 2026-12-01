package com.leap.library.service;

import com.leap.library.exception.ConflictException;
import com.leap.library.exception.NotFoundException;
import com.leap.library.model.Book;
import com.leap.library.model.Loan;
import com.leap.library.model.Member;
import com.leap.library.repository.BookRepository;
import com.leap.library.repository.LoanRepository;
import com.leap.library.repository.MemberRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * SERVICE LAYER: runs a use case from start to finish.
 *
 * It loads what's needed, asks the domain objects to do the work, saves the result
 * and triggers side effects. It holds no business rules of its own. Each public
 * method is one transaction, so a failure part-way through rolls everything back.
 */
@Service
@Transactional
public class LoanService {

    private final MemberRepository memberRepository;
    private final BookRepository bookRepository;
    private final LoanRepository loanRepository;
    private final NotificationService notifications;
    private final Clock clock;

    public LoanService(MemberRepository memberRepository,
                       BookRepository bookRepository,
                       LoanRepository loanRepository,
                       NotificationService notifications,
                       Clock clock) {
        this.memberRepository = memberRepository;
        this.bookRepository = bookRepository;
        this.loanRepository = loanRepository;
        this.notifications = notifications;
        this.clock = clock;
    }

    public Loan borrow(Long memberId, Long bookId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new NotFoundException("Member", memberId));
        Book book = bookRepository.findById(bookId)
                .orElseThrow(() -> new NotFoundException("Book", bookId));

        // The rules are checked in the same order as the original fat controller:
        // suspended -> fines -> loan limit -> duplicate -> availability
        List<Loan> activeLoans = loanRepository.findByMemberIdAndReturnedOnIsNull(memberId);
        member.assertCanBorrow(activeLoans.size());

        // This rule spans several loans, so it lives here rather than in one entity
        if (activeLoans.stream().anyMatch(loan -> loan.isFor(book))) {
            throw new ConflictException("Member already has this book on loan");
        }

        Loan loan = loanRepository.save(Loan.open(member, book, LocalDate.now(clock)));
        notifications.loanCreated(loan);
        return loan;
    }

    public Loan returnBook(Long loanId) {
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new NotFoundException("Loan", loanId));

        BigDecimal fine = loan.close(LocalDate.now(clock));

        if (fine.signum() > 0) {
            notifications.lateFineCharged(loan);
        }
        // No save() calls: the loan, its member and its book are managed by JPA,
        // so their changes are flushed when the transaction commits.
        return loan;
    }
}
