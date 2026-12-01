package com.leap.library;

import com.leap.library.model.Loan;
import com.leap.library.repository.BookRepository;
import com.leap.library.repository.LoanRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * CHARACTERIZATION TESTS, copied unchanged from the fat-controller version
 * except for the one bug the refactor fixed (see loanHistoryRespectsPremiumGracePeriod).
 *
 * They only go through HTTP, so they passed before the refactor and still pass after.
 * The rules themselves are now also covered by fast plain-JUnit tests in the model package.
 *
 * Each test runs in a transaction that is rolled back, so the seed data
 * (see DataSeeder) is the same at the start of every test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LibraryControllerTest {

    private static final long ALICE = 1, BOB = 2, CAROL = 3, DAN = 4;
    private static final long CLEAN_CODE = 1, REFACTORING = 2, DDD = 3, PRAGMATIC = 4;

    @Autowired
    MockMvc mvc;

    @Autowired
    LoanRepository loanRepository;

    @Autowired
    BookRepository bookRepository;

    private String borrowJson(long memberId, long bookId) {
        return "{\"memberId\": " + memberId + ", \"bookId\": " + bookId + "}";
    }

    private Long activeLoanId(long memberId, long bookId) {
        return loanRepository.findByMemberIdAndReturnedOnIsNull(memberId).stream()
                .filter(l -> l.getBook().getId().equals(bookId))
                .map(Loan::getId)
                .findFirst()
                .orElseThrow();
    }

    // ---------- borrowing ----------

    @Test
    void standardMemberBorrowsForFourteenDays() throws Exception {
        mvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content(borrowJson(ALICE, CLEAN_CODE)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookTitle").value("Clean Code"))
                .andExpect(jsonPath("$.dueDate").value(LocalDate.now().plusDays(14).toString()));

        assertThat(bookRepository.findById(CLEAN_CODE).orElseThrow().getAvailableCopies()).isEqualTo(1);
    }

    @Test
    void premiumMemberBorrowsForTwentyEightDays() throws Exception {
        mvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content(borrowJson(BOB, CLEAN_CODE)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dueDate").value(LocalDate.now().plusDays(28).toString()));
    }

    @Test
    void standardMemberIsLimitedToThreeLoans() throws Exception {
        // Alice already has 2 loans, so the 3rd succeeds...
        mvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content(borrowJson(ALICE, CLEAN_CODE)))
                .andExpect(status().isCreated());

        // ...and the 4th is rejected
        mvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content(borrowJson(ALICE, REFACTORING)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Loan limit of 3 reached"));
    }

    @Test
    void cannotBorrowWhenNoCopiesAvailable() throws Exception {
        mvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content(borrowJson(ALICE, DDD)))
                .andExpect(status().isConflict());
    }

    @Test
    void cannotBorrowTheSameBookTwice() throws Exception {
        mvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content(borrowJson(ALICE, PRAGMATIC)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Member already has this book on loan"));
    }

    @Test
    void memberOwingMoreThanTenDollarsCannotBorrow() throws Exception {
        mvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content(borrowJson(CAROL, CLEAN_CODE)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void suspendedMemberCannotBorrow() throws Exception {
        mvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content(borrowJson(DAN, CLEAN_CODE)))
                .andExpect(status().isForbidden());
    }

    @Test
    void unknownMemberIsNotFound() throws Exception {
        mvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content(borrowJson(99, CLEAN_CODE)))
                .andExpect(status().isNotFound());
    }

    @Test
    void missingFieldsAreABadRequest() throws Exception {
        mvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"memberId\": 1}"))
                .andExpect(status().isBadRequest());
    }

    // ---------- returning ----------

    @Test
    void lateReturnChargesTwentyFiveCentsPerDay() throws Exception {
        Long overdueLoan = activeLoanId(ALICE, 5); // Effective Java, 6 days late

        mvc.perform(post("/api/loans/{id}/return", overdueLoan))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fineCharged").value(1.5))
                .andExpect(jsonPath("$.memberOutstandingFines").value(1.5));
    }

    @Test
    void premiumMemberReturningInsideGracePeriodPaysNothing() throws Exception {
        Long bobsLoan = activeLoanId(BOB, DDD); // 1 day late, 2-day grace

        mvc.perform(post("/api/loans/{id}/return", bobsLoan))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fineCharged").value(0));

        assertThat(bookRepository.findById(DDD).orElseThrow().getAvailableCopies()).isEqualTo(1);
    }

    @Test
    void cannotReturnTheSameLoanTwice() throws Exception {
        Long loan = activeLoanId(ALICE, PRAGMATIC);

        mvc.perform(post("/api/loans/{id}/return", loan)).andExpect(status().isOk());
        mvc.perform(post("/api/loans/{id}/return", loan)).andExpect(status().isConflict());
    }

    // ---------- loan history ----------

    @Test
    void loanHistoryShowsStatusAndEstimatedFine() throws Exception {
        mvc.perform(get("/api/members/{id}/loans", ALICE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.bookTitle == 'Effective Java')].status").value("OVERDUE"))
                .andExpect(jsonPath("$[?(@.bookTitle == 'Effective Java')].estimatedFine").value(1.5));
    }

    /**
     * BUG FIXED BY THE REFACTOR. In the fat-controller version this test was
     * knownBug_loanHistoryIgnoresPremiumGracePeriod and expected 0.25, because
     * the copy-pasted fine calculation forgot the grace period.
     *
     * Now loan history and returnBook() both call Loan.calculateFine(), so they
     * agree: Bob owes nothing.
     */
    @Test
    void loanHistoryRespectsPremiumGracePeriod() throws Exception {
        mvc.perform(get("/api/members/{id}/loans", BOB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("OVERDUE"))
                .andExpect(jsonPath("$[0].estimatedFine").value(0));
    }

    // ---------- paying fines ----------

    @Test
    void payingAllFinesReactivatesASuspendedMember() throws Exception {
        mvc.perform(post("/api/members/{id}/fines/payments", DAN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 30.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outstandingFines").value(0))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void cannotOverpayFines() throws Exception {
        mvc.perform(post("/api/members/{id}/fines/payments", CAROL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 50.00}"))
                .andExpect(status().isBadRequest());
    }
}
