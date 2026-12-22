package com.paytrace.tx;

import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class TransactionService {
    private final TransactionRepository repo;

    public TransactionService(TransactionRepository repo) {
        this.repo = repo;
    }

    public Dtos.Detail create(String key, Dtos.Create in) {
        return create(key, in, Instant.now());
    }

    public Dtos.Detail create(String key, Dtos.Create in, Instant at) {
        var existing = repo.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            Transaction t = existing.get();
            boolean same = t.externalRef.equals(in.externalRef())
                    && t.amount.compareTo(in.amount()) == 0
                    && t.currency.equals(in.currency())
                    && t.method == in.method()
                    && t.merchantRef.equals(in.merchantRef())
                    && t.customerRef.equals(in.customerRef());
            if (!same) throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Idempotency key was already used for a different request");
            return detail(t);
        }
        Transaction t = new Transaction();
        t.idempotencyKey = key;
        t.externalRef = in.externalRef();
        t.merchantRef = in.merchantRef();
        t.customerRef = in.customerRef();
        t.amount = in.amount();
        t.currency = in.currency();
        t.method = in.method();
        t.createdAt = at;
        t.reconciliationStatus = Types.ReconciliationStatus.NOT_RUN;
        add(t, Types.Source.BANK, in.bankStatus());
        add(t, Types.Source.GATEWAY, in.gatewayStatus());
        add(t, Types.Source.MERCHANT, in.merchantStatus());
        t.status = overall(in.bankStatus(), in.gatewayStatus(), in.merchantStatus());
        t.events.add(new Event("Transaction recorded as " + t.status, t.createdAt));
        return detail(repo.saveAndFlush(t));
    }

    private void add(Transaction t, Types.Source source, Types.SourceStatus status) {
        if (status == null) return;
        SourceRecord r = new SourceRecord();
        r.source = source;
        r.status = status;
        r.amount = t.amount;
        r.currency = t.currency;
        t.records.add(r);
        t.events.add(new Event(source + " reported " + status, t.createdAt));
    }

    static Types.Status overall(Types.SourceStatus b, Types.SourceStatus g, Types.SourceStatus m) {
        if (b == null || g == null || m == null) return Types.Status.INCONSISTENT;
        if (b == g && g == m) return Types.Status.valueOf(b.name());
        boolean pending = b == Types.SourceStatus.PENDING || g == Types.SourceStatus.PENDING
                || m == Types.SourceStatus.PENDING;
        return pending ? Types.Status.PENDING : Types.Status.INCONSISTENT;
    }

    @Transactional(readOnly = true)
    public Dtos.PageResult search(String q, Types.Status status, Types.Method method,
            Instant from, Instant to, BigDecimal min, BigDecimal max, Pageable pageable) {
        Specification<Transaction> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                var byRef = cb.like(cb.lower(root.get("externalRef")), "%" + q.toLowerCase() + "%");
                p.add(q.matches("\\d{1,18}")
                        ? cb.or(byRef, cb.equal(root.get("id"), Long.valueOf(q))) : byRef);
            }
            if (status != null) p.add(cb.equal(root.get("status"), status));
            if (method != null) p.add(cb.equal(root.get("method"), method));
            if (from != null) p.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            if (to != null) p.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            if (min != null) p.add(cb.greaterThanOrEqualTo(root.get("amount"), min));
            if (max != null) p.add(cb.lessThanOrEqualTo(root.get("amount"), max));
            return cb.and(p.toArray(Predicate[]::new));
        };
        var page = repo.findAll(spec, pageable);
        return new Dtos.PageResult(page.map(this::summary).getContent(),
                page.getNumber(), page.getSize(), page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public Dtos.Detail get(Long id) {
        return detail(find(id));
    }

    @Transactional(readOnly = true)
    public List<Dtos.TimelineEntry> timeline(Long id) {
        return find(id).events.stream()
                .map(e -> new Dtos.TimelineEntry(e.detail, e.occurredAt)).toList();
    }

    private Transaction find(Long id) {
        return repo.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found"));
    }

    private Dtos.Summary summary(Transaction t) {
        return new Dtos.Summary(t.id, t.externalRef, t.amount, t.currency, t.method,
                t.status, t.reconciliationStatus, t.createdAt);
    }

    private Dtos.Detail detail(Transaction t) {
        return new Dtos.Detail(summary(t), t.merchantRef, t.customerRef, t.records.stream()
                .map(r -> new Dtos.Record(r.source, r.status, r.amount, r.currency)).toList());
    }
}
