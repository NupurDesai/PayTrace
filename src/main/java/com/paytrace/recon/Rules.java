package com.paytrace.recon;

import com.paytrace.tx.*;
import com.paytrace.tx.Types.Source;
import com.paytrace.tx.Types.SourceStatus;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/** Pure rules: no database access and no changes to the source records. */
public final class Rules {
    public enum Outcome { MATCHED, AWAITING, AUTO_RESOLVED, MANUAL_REVIEW }
    public record Verdict(Outcome outcome, boolean missing, String reason) {}

    public static Verdict evaluate(Transaction t, boolean duplicate, Instant now, Duration delay) {
        Map<Source, SourceRecord> by = new EnumMap<>(Source.class);
        t.records.forEach(r -> by.put(r.source, r));


by.forEach((source, record) -> {
    System.out.println(
            "DEBUG " + source
            + " | status=" + record.status
            + " | amount=" + record.amount
            + " | currency=" + record.currency
    );
});

        List<String> issues = new ArrayList<>();
        boolean missing = false;
        for (Source s : Source.values()) {
            SourceRecord r = by.get(s);
            if (r == null) {
                issues.add("Missing " + s + " record");
                missing = true;
            } else if (r.amount.compareTo(t.amount) != 0 || !r.currency.equals(t.currency)) {
                issues.add(s + " amount or currency differs: " + r.currency + " " + r.amount.toPlainString());
            }
        }
        if (duplicate) issues.add("Possible duplicate charge within 5 minutes");
        if (!issues.isEmpty()) return manual(missing, String.join("; ", issues));

        SourceStatus bank = by.get(Source.BANK).status;
        SourceStatus gateway = by.get(Source.GATEWAY).status;
        SourceStatus merchant = by.get(Source.MERCHANT).status;
        boolean pending = bank == SourceStatus.PENDING || gateway == SourceStatus.PENDING
                || merchant == SourceStatus.PENDING;

// All three systems agree on a final status.
if (bank == gateway && gateway == merchant && !pending) {
    return new Verdict(
            Outcome.MATCHED,
            false,
            "All records agree on amount, currency and status"
    );
}


        String seen = "Bank " + bank + ", gateway " + gateway + ", merchant " + merchant;

// Give external systems time to send their confirmations.
if (pending && Duration.between(t.createdAt, now).compareTo(delay) < 0) {
    return new Verdict(
            Outcome.AWAITING,
            false,
            "Waiting for confirmation. " + seen
    );
}

// Safe case: bank and gateway agree on a final status.
// Merchant confirmation is still pending after the configured delay.
if (bank == gateway
        && bank != SourceStatus.PENDING
        && merchant == SourceStatus.PENDING) {
    return new Verdict(
            Outcome.AUTO_RESOLVED,
            false,
            "Bank and gateway agree on " + bank
                    + "; merchant confirmation remained pending after the waiting period"
    );
}

        return manual(false, (pending ? "Delayed confirmation. " : "Status mismatch. ") + seen);
    }

    private static Verdict manual(boolean missing, String reason) {
        return new Verdict(Outcome.MANUAL_REVIEW, missing, reason);
    }

    /** IDs of successful charges that repeat an earlier one from the same customer. */
    public static Set<Long> duplicates(List<Transaction> all) {
        Map<String, Instant> last = new HashMap<>();
        Set<Long> ids = new HashSet<>();
        all.stream().sorted(Comparator.comparing((Transaction t) -> t.createdAt)).forEach(t -> {
            boolean charged = t.records.stream()
                    .anyMatch(r -> r.source == Source.BANK && r.status == SourceStatus.SUCCESS);
            if (!charged) return;
            String key = t.merchantRef + "|" + t.customerRef + "|" + t.currency + "|"
                    + t.amount.stripTrailingZeros().toPlainString();
            Instant before = last.put(key, t.createdAt);
            if (before != null && Duration.between(before, t.createdAt).toMinutes() < 5) ids.add(t.id);
        });
        return ids;
    }
}
