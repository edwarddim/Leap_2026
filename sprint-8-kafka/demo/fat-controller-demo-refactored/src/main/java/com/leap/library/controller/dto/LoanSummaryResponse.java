package com.leap.library.controller.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.leap.library.model.Loan;
import com.leap.library.model.LoanStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One row of a member's loan history. Null fields are left out of the JSON, so
 * estimatedFine only appears on OVERDUE loans and fineCharged only on RETURNED ones.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record LoanSummaryResponse(Long loanId, String bookTitle, LocalDate borrowedOn, LocalDate dueDate,
                                  LoanStatus status, BigDecimal estimatedFine, BigDecimal fineCharged) {

    public static LoanSummaryResponse from(Loan loan, LocalDate today) {
        LoanStatus status = loan.statusOn(today);
        return new LoanSummaryResponse(
                loan.getId(),
                loan.getBook().getTitle(),
                loan.getBorrowedOn(),
                loan.getDueDate(),
                status,
                // The SAME fine rule that returnBook() uses, so the two can no longer disagree
                status == LoanStatus.OVERDUE ? loan.calculateFine(today) : null,
                status == LoanStatus.RETURNED ? loan.getFineCharged() : null);
    }
}
