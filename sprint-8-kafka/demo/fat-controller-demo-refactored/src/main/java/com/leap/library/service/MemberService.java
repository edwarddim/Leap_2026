package com.leap.library.service;

import com.leap.library.exception.NotFoundException;
import com.leap.library.model.Loan;
import com.leap.library.model.Member;
import com.leap.library.repository.LoanRepository;
import com.leap.library.repository.MemberRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@Service
@Transactional
public class MemberService {

    /**
     * A member's loans plus the date they were evaluated on, so the controller can
     * show status and estimated fines without ever reading the clock itself.
     */
    public record LoanHistory(List<Loan> loans, LocalDate asOf) {
    }

    private final MemberRepository memberRepository;
    private final LoanRepository loanRepository;
    private final NotificationService notifications;
    private final Clock clock;

    public MemberService(MemberRepository memberRepository,
                         LoanRepository loanRepository,
                         NotificationService notifications,
                         Clock clock) {
        this.memberRepository = memberRepository;
        this.loanRepository = loanRepository;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public LoanHistory getLoanHistory(Long memberId) {
        if (!memberRepository.existsById(memberId)) {
            throw new NotFoundException("Member", memberId);
        }
        List<Loan> loans = loanRepository.findByMemberIdOrderByBorrowedOnDesc(memberId);
        return new LoanHistory(loans, LocalDate.now(clock));
    }

    public Member payFines(Long memberId, BigDecimal amount) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new NotFoundException("Member", memberId));

        boolean reactivated = member.payFines(amount);

        if (reactivated) {
            notifications.accountReactivated(member);
        }
        return member;
    }
}
