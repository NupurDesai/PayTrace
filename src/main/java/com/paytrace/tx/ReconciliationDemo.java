package com.paytrace.tx;

import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Adds one duplicate charge and one amount mismatch to the demo data. */
@Component
@org.springframework.core.annotation.Order(2)
public class ReconciliationDemo implements CommandLineRunner {
    private final TransactionService service;
    private final TransactionRepository repo;
    private final TransactionTemplate tx;

    public ReconciliationDemo(TransactionService service, TransactionRepository repo, TransactionTemplate tx) {
        this.service = service;
        this.repo = repo;
        this.tx = tx;
    }

    @Override
    public void run(String... args) {
        if (repo.findByIdempotencyKey("demo-dup-1").isPresent()) return;
        Instant at = Instant.now().minusSeconds(7200);
        add("demo-dup-1", "SIM-DUP-1", "CUSTOMER-DUP", at);
        add("demo-dup-2", "SIM-DUP-2", "CUSTOMER-DUP", at.plusSeconds(20));
        service.create("demo-lag", new Dtos.Create("SIM-LAG", "MERCHANT-2", "CUSTOMER-LAG",
                new BigDecimal("450.00"), "INR", Types.Method.CARD, Types.SourceStatus.SUCCESS,
                Types.SourceStatus.SUCCESS, Types.SourceStatus.PENDING), at);
        Long id = add("demo-amount", "SIM-AMOUNT", "CUSTOMER-AMT", at);
        tx.executeWithoutResult(s -> repo.findById(id).orElseThrow().records.stream()
                .filter(r -> r.source == Types.Source.BANK)
                .forEach(r -> r.amount = new BigDecimal("950.00")));
    }

    private Long add(String key, String ref, String customer, Instant at) {
        var ok = Types.SourceStatus.SUCCESS;
        return service.create(key, new Dtos.Create(ref, "MERCHANT-1", customer, new BigDecimal("999.00"),
                "INR", Types.Method.UPI, ok, ok, ok), at).transaction().id();
    }
}
