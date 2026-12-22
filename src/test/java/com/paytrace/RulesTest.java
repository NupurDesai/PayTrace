
package com.paytrace;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import java.util.Set;
import com.paytrace.recon.Rules;
import com.paytrace.tx.*;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class RulesTest {

    private Transaction transaction(
            String bank, String gateway, String merchant,
            Duration age) {

        Transaction t = new Transaction();
        t.id = 1L;
        t.amount = BigDecimal.TEN;
        t.currency = "INR";

        Instant now = Instant.now();
        t.createdAt = now.minus(age);

        String[] statuses = {bank, gateway, merchant};

        for (int i = 0; i < 3; i++) {
            if (statuses[i] == null) continue;

            SourceRecord r = new SourceRecord();
            r.source = Types.Source.values()[i];
            r.status = Types.SourceStatus.valueOf(statuses[i]);
            r.amount = BigDecimal.TEN;
            r.currency = "INR";
            t.records.add(r);
        }

        return t;
    }

    private Rules.Verdict evaluate(
            Transaction t, Duration age, boolean duplicate) {

        Instant now = Instant.now();
        t.createdAt = now.minus(age);

        return Rules.evaluate(
                t, duplicate, now, Duration.ofMinutes(30)
        );
    }


    private Transaction duplicateCandidate(
        Long id, Instant createdAt, String customer) {

    Transaction t = new Transaction();
    t.id = id;
    t.createdAt = createdAt;
    t.merchantRef = "MERCHANT-1";
    t.customerRef = customer;
    t.amount = new BigDecimal("499.00");
    t.currency = "INR";

    SourceRecord bank = new SourceRecord();
    bank.source = Types.Source.BANK;
    bank.status = Types.SourceStatus.SUCCESS;
    bank.amount = t.amount;
    bank.currency = t.currency;

    t.records.add(bank);
    return t;
}
@Test
void repeatedSuccessfulBankChargeWithinFiveMinutesShouldBeDuplicate() {
    Instant time = Instant.parse("2026-12-22T10:00:00Z");

    Transaction first = duplicateCandidate(1L, time, "CUSTOMER-1");
    Transaction second = duplicateCandidate(
            2L, time.plus(Duration.ofMinutes(4)), "CUSTOMER-1");

    Set<Long> duplicates = Rules.duplicates(List.of(first, second));

    assertEquals(Set.of(2L), duplicates);
}

@Test
void repeatedChargeAfterFiveMinutesShouldNotBeDuplicate() {
    Instant time = Instant.parse("2026-12-22T10:00:00Z");

    Transaction first = duplicateCandidate(1L, time, "CUSTOMER-1");
    Transaction second = duplicateCandidate(
            2L, time.plus(Duration.ofMinutes(5)), "CUSTOMER-1");

    Set<Long> duplicates = Rules.duplicates(List.of(first, second));

    assertTrue(duplicates.isEmpty());
}

@Test
void chargesFromDifferentCustomersShouldNotBeDuplicates() {
    Instant time = Instant.parse("2026-12-22T10:00:00Z");

    Transaction first = duplicateCandidate(1L, time, "CUSTOMER-1");
    Transaction second = duplicateCandidate(
            2L, time.plus(Duration.ofMinutes(1)), "CUSTOMER-2");

    Set<Long> duplicates = Rules.duplicates(List.of(first, second));

    assertTrue(duplicates.isEmpty());
}

    private Rules.Outcome outcome(
            String bank, String gateway, String merchant,
            Duration age) {

        return evaluate(
                transaction(bank, gateway, merchant, age),
                age, false
        ).outcome();
    }

    private Rules.Outcome outcome(
            String bank, String gateway, String merchant) {
        return outcome(bank, gateway, merchant, Duration.ZERO);
    }

    @Test
    void matchingRecordsShouldBeMatched() {
        assertEquals(Rules.Outcome.MATCHED,
                outcome("SUCCESS", "SUCCESS", "SUCCESS"));
    }

    @Test
    void merchantPendingShouldAwaitConfirmation() {
        assertEquals(Rules.Outcome.AWAITING,
                outcome("SUCCESS", "SUCCESS", "PENDING"));
    }

    @Test
    void merchantPendingAfterDelayShouldAutoResolve() {
        assertEquals(Rules.Outcome.AUTO_RESOLVED,
                outcome("SUCCESS", "SUCCESS", "PENDING",
                        Duration.ofMinutes(31)));
    }

    @Test
    void merchantPendingAtExactDelayShouldAutoResolve() {
        assertEquals(Rules.Outcome.AUTO_RESOLVED,
                outcome("SUCCESS", "SUCCESS", "PENDING",
                        Duration.ofMinutes(30)));
    }

    @Test
    void gatewayPendingAfterDelayShouldRequireManualReview() {
        assertEquals(Rules.Outcome.MANUAL_REVIEW,
                outcome("SUCCESS", "PENDING", "PENDING",
                        Duration.ofMinutes(31)));
    }

    @Test
    void failedMerchantShouldRequireManualReview() {
        assertEquals(Rules.Outcome.MANUAL_REVIEW,
                outcome("SUCCESS", "SUCCESS", "FAILED"));
    }

    @Test
    void missingRecordShouldRequireManualReview() {
        Rules.Verdict verdict = evaluate(
                transaction("SUCCESS", "SUCCESS", null,
                        Duration.ZERO),
                Duration.ZERO, false
        );

        assertEquals(Rules.Outcome.MANUAL_REVIEW, verdict.outcome());
        assertTrue(verdict.missing());
        assertTrue(verdict.reason().contains("Missing MERCHANT"));
    }

    @Test
    void amountMismatchShouldRequireManualReview() {
        Transaction t = transaction(
                "SUCCESS", "SUCCESS", "SUCCESS", Duration.ZERO);

        t.records.get(0).amount = new BigDecimal("20");

        Rules.Verdict verdict = evaluate(t, Duration.ZERO, false);

        assertEquals(Rules.Outcome.MANUAL_REVIEW, verdict.outcome());
        assertTrue(verdict.reason().contains("amount or currency differs"));
    }

    @Test
    void currencyMismatchShouldRequireManualReview() {
        Transaction t = transaction(
                "SUCCESS", "SUCCESS", "SUCCESS", Duration.ZERO);

        t.records.get(0).currency = "USD";

        Rules.Verdict verdict = evaluate(t, Duration.ZERO, false);

        assertEquals(Rules.Outcome.MANUAL_REVIEW, verdict.outcome());
        assertTrue(verdict.reason().contains("amount or currency differs"));
    }

    @Test
    void duplicateTransactionShouldRequireManualReview() {
        Transaction t = transaction(
                "SUCCESS", "SUCCESS", "SUCCESS", Duration.ZERO);

        Rules.Verdict verdict = evaluate(t, Duration.ZERO, true);

        assertEquals(Rules.Outcome.MANUAL_REVIEW, verdict.outcome());
        assertTrue(verdict.reason().contains("Possible duplicate"));
    }

    @Test
    void conflictingFinalStatusesShouldRequireManualReview() {
        assertEquals(Rules.Outcome.MANUAL_REVIEW,
                outcome("SUCCESS", "FAILED", "SUCCESS"));
    }
}