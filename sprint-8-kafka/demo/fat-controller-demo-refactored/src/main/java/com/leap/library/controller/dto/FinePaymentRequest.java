package com.leap.library.controller.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/**
 * @Positive rejects bad input at the HTTP edge. Member.payFines() checks again,
 * because the domain never trusts its callers (a batch job might skip validation).
 */
public record FinePaymentRequest(@NotNull @Positive BigDecimal amount) {
}
