package com.leap.library.controller;

import com.leap.library.controller.dto.BorrowRequest;
import com.leap.library.controller.dto.FinePaymentRequest;
import com.leap.library.controller.dto.FinePaymentResponse;
import com.leap.library.controller.dto.LoanResponse;
import com.leap.library.controller.dto.LoanSummaryResponse;
import com.leap.library.controller.dto.ReturnResponse;
import com.leap.library.model.Loan;
import com.leap.library.model.Member;
import com.leap.library.service.LoanService;
import com.leap.library.service.MemberService;
import com.leap.library.service.MemberService.LoanHistory;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * THE SKINNY CONTROLLER.
 *
 * Its only job is HTTP: turn the request into a service call, then turn the result
 * into a response. No repositories, no business rules, no LocalDate.now(),
 * no error-handling if-blocks (see ApiExceptionHandler).
 */
@RestController
@RequestMapping("/api")
public class LibraryController {

    private final LoanService loanService;
    private final MemberService memberService;

    public LibraryController(LoanService loanService, MemberService memberService) {
        this.loanService = loanService;
        this.memberService = memberService;
    }

    @PostMapping("/loans")
    public ResponseEntity<LoanResponse> borrowBook(@Valid @RequestBody BorrowRequest request) {
        Loan loan = loanService.borrow(request.memberId(), request.bookId());
        return ResponseEntity.status(HttpStatus.CREATED).body(LoanResponse.from(loan));
    }

    @PostMapping("/loans/{loanId}/return")
    public ReturnResponse returnBook(@PathVariable Long loanId) {
        return ReturnResponse.from(loanService.returnBook(loanId));
    }

    @GetMapping("/members/{memberId}/loans")
    public List<LoanSummaryResponse> getMemberLoans(@PathVariable Long memberId) {
        LoanHistory history = memberService.getLoanHistory(memberId);
        return history.loans().stream()
                .map(loan -> LoanSummaryResponse.from(loan, history.asOf()))
                .toList();
    }

    @PostMapping("/members/{memberId}/fines/payments")
    public FinePaymentResponse payFines(@PathVariable Long memberId,
                                        @Valid @RequestBody FinePaymentRequest request) {
        Member member = memberService.payFines(memberId, request.amount());
        return FinePaymentResponse.from(member, request.amount());
    }
}
