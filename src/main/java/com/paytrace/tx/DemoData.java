package com.paytrace.tx;

import java.math.BigDecimal;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
@org.springframework.core.annotation.Order(1)
public class DemoData implements CommandLineRunner {
    private final TransactionService service;
    private final TransactionRepository repo;

    public DemoData(TransactionService service, TransactionRepository repo) {
        this.service = service;
        this.repo = repo;
    }

    @Override
    public void run(String... args) {
        if (repo.count() > 0) return;
        var ok = Types.SourceStatus.SUCCESS;
        var bad = Types.SourceStatus.FAILED;
        var wait = Types.SourceStatus.PENDING;
        Types.SourceStatus[][] cases = {
            {ok, ok, ok}, {ok, ok, ok}, {bad, bad, bad}, {ok, ok, bad}, {ok, wait, wait}, {ok, ok, null}};
        for (int i = 1; i <= 60; i++) {
            var c = cases[i % cases.length];
            service.create("seed-" + i, new Dtos.Create("SIM-" + (10000 + i), "MERCHANT-" + (i % 5),
                    "CUSTOMER-" + (i % 17), BigDecimal.valueOf(100 + i * 37L), "INR",
                    Types.Method.values()[i % 4], c[0], c[1], c[2]),
                    java.time.Instant.now().minus(java.time.Duration.ofDays(i % 13)));
        }
    }
}
