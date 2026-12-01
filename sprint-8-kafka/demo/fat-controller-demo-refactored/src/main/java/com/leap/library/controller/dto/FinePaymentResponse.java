package com.leap.library.controller.dto;

import com.leap.library.model.Member;

import java.math.BigDecimal;

public record FinePaymentResponse(Long memberId, BigDecimal amountPaid,
                                  BigDecimal outstandingFines, boolean active) {

    public static FinePaymentResponse from(Member member, BigDecimal amountPaid) {
        return new FinePaymentResponse(
                member.getId(),
                amountPaid,
                member.getOutstandingFines(),
                member.isActive());
    }
}
