package com.paytrace;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.paytrace.recon.Rules;
import com.paytrace.tx.*;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class RulesTest {
    private Rules.Outcome outcome(String bank, String gateway, String merchant) {
        Transaction t = new Transaction();
        t.amount = BigDecimal.TEN;
        t.currency = "INR";
        t.createdAt = Instant.now();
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
        return Rules.evaluate(t, false, Instant.now(), Duration.ofMinutes(30)).outcome();
    }

    @Test
    void rules() {
        assertEquals(Rules.Outcome.MATCHED, outcome("SUCCESS", "SUCCESS", "SUCCESS"));
        assertEquals(Rules.Outcome.AUTO_RESOLVED, outcome("SUCCESS", "SUCCESS", "PENDING"));
        assertEquals(Rules.Outcome.AWAITING, outcome("SUCCESS", "PENDING", "PENDING"));
        assertEquals(Rules.Outcome.MANUAL_REVIEW, outcome("SUCCESS", "SUCCESS", "FAILED"));
        assertEquals(Rules.Outcome.MANUAL_REVIEW, outcome("SUCCESS", "SUCCESS", null));
    }
}
