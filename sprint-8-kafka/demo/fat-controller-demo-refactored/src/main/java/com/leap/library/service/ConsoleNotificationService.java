package com.leap.library.service;

import com.leap.library.model.Loan;
import com.leap.library.model.Member;
import org.springframework.stereotype.Component;

/** Demo implementation: "sends" emails by printing them. */
@Component
public class ConsoleNotificationService implements NotificationService {

    @Override
    public void loanCreated(Loan loan) {
        send(loan.getMember(), "You borrowed '" + loan.getBook().getTitle()
                + "'. Please return it by " + loan.getDueDate() + ".");
    }

    @Override
    public void lateFineCharged(Loan loan) {
        send(loan.getMember(), "'" + loan.getBook().getTitle() + "' was returned late. A fine of $"
                + loan.getFineCharged() + " has been added to your account.");
    }

    @Override
    public void accountReactivated(Member member) {
        send(member, "Your account has been reactivated.");
    }

    private void send(Member to, String message) {
        System.out.println("EMAIL to " + to.getEmail() + ": " + message);
    }
}
