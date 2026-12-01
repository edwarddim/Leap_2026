package com.leap.library.controller.dto;

import com.leap.library.model.Loan;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ReturnResponse(Long loanId, String bookTitle, LocalDate returnedOn, BigDecimal fineCharged,
                             BigDecimal memberOutstandingFines, boolean memberActive) {

    public static ReturnResponse from(Loan loan) {
        return new ReturnResponse(
                loan.getId(),
                loan.getBook().getTitle(),
                loan.getReturnedOn(),
                loan.getFineCharged(),
                loan.getMember().getOutstandingFines(),
                loan.getMember().isActive());
    }
}
