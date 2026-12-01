package com.leap.library.service;

import com.leap.library.model.Loan;
import com.leap.library.model.Member;

/**
 * Replaces the System.out.println "emails" that were inside the controller.
 * Swap the implementation for real email or a Kafka publisher without touching the services.
 */
public interface NotificationService {

    void loanCreated(Loan loan);

    void lateFineCharged(Loan loan);

    void accountReactivated(Member member);
}
