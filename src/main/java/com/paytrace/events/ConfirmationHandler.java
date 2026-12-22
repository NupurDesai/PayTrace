package com.paytrace.events;

import com.paytrace.audit.AuditService;
import com.paytrace.tx.*;
import java.time.Instant;
import java.time.OffsetDateTime;
import org.slf4j.MDC;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConfirmationHandler {
    private final TransactionRepository repo;
    private final JdbcClient db;
    private final AuditService audit;

    public ConfirmationHandler(TransactionRepository repo, JdbcClient db, AuditService audit) {
        this.repo = repo;
        this.db = db;
        this.audit = audit;
    }

    /** A repeated event id is ignored. Only pending or missing records can change. */
    @Transactional
    public void apply(PaymentEvents.Confirmation c) {
        if (db.sql("select count(*) from processed_events where event_id = ?")
                .param(c.eventId()).query(Long.class).single() > 0) return;
        db.sql("insert into processed_events values (?, ?)").params(c.eventId(), OffsetDateTime.now()).update();
        Transaction t = repo.findById(c.transactionId()).orElseThrow();
        SourceRecord r = t.records.stream().filter(x -> x.source == c.source()).findFirst().orElse(null);
        String before = r == null ? "MISSING" : r.status.name();
        if (r == null) {
            r = new SourceRecord();
            r.source = c.source();
            r.amount = t.amount;
            r.currency = t.currency;
            t.records.add(r);
        } else if (r.status != Types.SourceStatus.PENDING) {
            return;
        }
        r.status = c.status();
        var states = t.records.stream().map(x -> x.status).distinct().toList();
        t.status = t.records.size() == 3 && states.size() == 1 ? Types.Status.valueOf(states.get(0).name())
                : states.contains(Types.SourceStatus.PENDING) ? Types.Status.PENDING : Types.Status.INCONSISTENT;
        t.reconciliationStatus = Types.ReconciliationStatus.NOT_RUN;
        t.events.add(new Event(c.source() + " confirmed " + c.status() + " by event", Instant.now()));
        MDC.put("correlationId", c.eventId());
        audit.record("kafka", "CONFIRMATION", c.source() + " of transaction " + t.id, before, r.status.name());
        MDC.remove("correlationId");
    }
}
