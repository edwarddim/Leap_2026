package com.leap.library.repository;

import com.leap.library.model.Loan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LoanRepository extends JpaRepository<Loan, Long> {

    /** Loans the member still has out (not yet returned). */
    List<Loan> findByMemberIdAndReturnedOnIsNull(Long memberId);

    List<Loan> findByMemberIdOrderByBorrowedOnDesc(Long memberId);
}
