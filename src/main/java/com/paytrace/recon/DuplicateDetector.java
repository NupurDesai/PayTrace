
package com.paytrace.recon;

import com.paytrace.tx.Transaction;
import com.paytrace.tx.SourceRecord;
import com.paytrace.tx.Types.Source;
import com.paytrace.tx.Types.SourceStatus;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Stateful duplicate detector.
 *
 * Transactions must be supplied in chronological order.
 * Retains only successful charges from the preceding five-minute window.
 */
public final class DuplicateDetector {

    private static final Duration WINDOW = Duration.ofMinutes(5);

    private record ChargeKey(
            String merchant,
            String customer,
            String currency,
            BigDecimal amount) {}

    private record Entry(ChargeKey key, Instant time, long sequence) {}

    private final Map<ChargeKey, Entry> latest = new HashMap<>();
    private final PriorityQueue<Entry> expiry =
            new PriorityQueue<>(
                    java.util.Comparator.comparing(Entry::time)
                            .thenComparingLong(Entry::sequence));

    private long sequence;

    /**
     * Returns true if this transaction repeats a successful bank charge
     * within the preceding five minutes.
     */
    public boolean isDuplicate(Transaction transaction) {

        Instant currentTime = transaction.createdAt;
        expireOldEntries(currentTime);

        boolean successfulBankCharge = transaction.records.stream()
                .anyMatch(record ->
                        record.source == Source.BANK
                                && record.status == SourceStatus.SUCCESS);

        if (!successfulBankCharge) {
            return false;
        }

        ChargeKey key = new ChargeKey(
                transaction.merchantRef,
                transaction.customerRef,
                transaction.currency,
                transaction.amount.stripTrailingZeros());

        Entry previous = latest.get(key);

        boolean duplicate = previous != null
                && Duration.between(previous.time(), currentTime)
                        .compareTo(WINDOW) < 0;

        Entry current = new Entry(key, currentTime, sequence++);
        latest.put(key, current);
        expiry.add(current);

        return duplicate;
    }

    private void expireOldEntries(Instant currentTime) {

        while (!expiry.isEmpty()
                && Duration.between(
                        expiry.peek().time(), currentTime)
                        .compareTo(WINDOW) >= 0) {

            Entry expired = expiry.poll();

            // Remove only if this is still the latest charge for this key.
            latest.remove(expired.key(), expired);
        }
    }

    int trackedChargeCount() {
        return latest.size();
    }
}
