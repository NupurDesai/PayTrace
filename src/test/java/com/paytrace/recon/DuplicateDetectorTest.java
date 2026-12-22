
package com.paytrace.recon;

import static org.junit.jupiter.api.Assertions.*;

import com.paytrace.tx.Transaction;
import com.paytrace.tx.SourceRecord;
import com.paytrace.tx.Types;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

class DuplicateDetectorTest {

    private Transaction transaction(
            long id, Instant time, String customer, String amount) {

        Transaction t = new Transaction();
        t.id = id;
        t.createdAt = time;
        t.merchantRef = "MERCHANT-1";
        t.customerRef = customer;
        t.amount = new BigDecimal(amount);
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
    void detectsDuplicateAcrossBatchBoundary() {
        Instant time = Instant.parse("2026-12-22T10:00:00Z");
        DuplicateDetector detector = new DuplicateDetector();

        Transaction first = transaction(
                1, time, "CUSTOMER-1", "499.00");

        Transaction second = transaction(
                2, time.plus(Duration.ofMinutes(2)),
                "CUSTOMER-1", "499.00");

        // Simulates the first batch.
        assertFalse(detector.isDuplicate(first));

        // Simulates the next batch using the same detector.
        assertTrue(detector.isDuplicate(second));
    }

    @Test
    void expiresChargesAtFiveMinuteBoundary() {
        Instant time = Instant.parse("2026-12-22T10:00:00Z");
        DuplicateDetector detector = new DuplicateDetector();

        assertFalse(detector.isDuplicate(
                transaction(1, time, "CUSTOMER-1", "499.00")));

        assertFalse(detector.isDuplicate(
                transaction(2, time.plus(Duration.ofMinutes(5)),
                        "CUSTOMER-1", "499.00")));
    }

    @Test
    void differentCustomersAreNotDuplicates() {
        Instant time = Instant.parse("2026-12-22T10:00:00Z");
        DuplicateDetector detector = new DuplicateDetector();

        assertFalse(detector.isDuplicate(
                transaction(1, time, "CUSTOMER-1", "499.00")));

        assertFalse(detector.isDuplicate(
                transaction(2, time.plus(Duration.ofMinutes(1)),
                        "CUSTOMER-2", "499.00")));
    }

    @Test
    void differentDecimalScalesRepresentSameCharge() {
        Instant time = Instant.parse("2026-12-22T10:00:00Z");
        DuplicateDetector detector = new DuplicateDetector();

        assertFalse(detector.isDuplicate(
                transaction(1, time, "CUSTOMER-1", "499.0")));

        assertTrue(detector.isDuplicate(
                transaction(2, time.plus(Duration.ofMinutes(1)),
                        "CUSTOMER-1", "499.00")));
    }
}
