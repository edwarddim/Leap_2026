package com.leap.library.controller.dto;

import com.leap.library.model.Loan;

import java.time.LocalDate;

public record LoanResponse(Long loanId, Long memberId, String bookTitle,
                           LocalDate borrowedOn, LocalDate dueDate) {

    public static LoanResponse from(Loan loan) {
        return new LoanResponse(
                loan.getId(),
                loan.getMember().getId(),
                loan.getBook().getTitle(),
                loan.getBorrowedOn(),
                loan.getDueDate());
    }
}
