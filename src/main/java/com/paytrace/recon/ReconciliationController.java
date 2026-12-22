package com.paytrace.recon;

import com.paytrace.ops.ExceptionService;
import com.paytrace.tx.*;
import java.security.Principal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/reconciliation")
public class ReconciliationController {
    record RunDetail(Run run, List<Result> results) {}

    private final TransactionRepository transactions;
    private final RunRepository runs;
    private final ResultRepository results;
    private final TransactionTemplate tx;
    private final Duration delay;
    private final ExceptionService cases;
    private final com.paytrace.audit.AuditService audit;

    public ReconciliationController(TransactionRepository transactions, RunRepository runs,
            ResultRepository results, TransactionTemplate tx, ExceptionService cases, com.paytrace.audit.AuditService audit,
            @Value("${reconciliation.delay-minutes:30}") long delayMinutes) {
        this.transactions = transactions;
        this.runs = runs;
        this.results = results;
        this.tx = tx;
        this.cases = cases;
        this.audit = audit;
        this.delay = Duration.ofMinutes(delayMinutes);
    }

    /** synchronized around the database transaction: one run at a time on a single instance. */
    @PostMapping("/run")
    public synchronized Run run(Principal user) {
        return start(user.getName());
    }

    @org.springframework.scheduling.annotation.Scheduled(
            initialDelayString = "${reconciliation.interval-ms:900000}",
            fixedDelayString = "${reconciliation.interval-ms:900000}")
    public synchronized void scheduled() {
        start("scheduler");
    }

    private Run start(String user) {
        return tx.execute(status -> {
            Run run = reconcile(user);
            audit.record(user, "RECONCILIATION", "run " + run.id, null,
                    run.matched + " matched, " + run.manualReview + " for review");
            return run;
        });
    }

    private Run reconcile(String user) {
        Run run = new Run();
        run.startedAt = run.completedAt = Instant.now();
        run.triggeredBy = user;
        runs.save(run);
        var all = transactions.findAll();
        var duplicates = Rules.duplicates(all);
        for (Transaction t : all) {
            var v = Rules.evaluate(t, duplicates.contains(t.id), run.startedAt, delay);
            run.total++;
            if (v.missing()) run.missing++;
            switch (v.outcome()) {
                case MATCHED -> {
                    run.matched++;
                    t.reconciliationStatus = Types.ReconciliationStatus.MATCHED;
                }
                case AUTO_RESOLVED -> {
                    run.mismatched++;
                    run.autoResolved++;
                    t.reconciliationStatus = Types.ReconciliationStatus.AUTO_RESOLVED;
                }
                case MANUAL_REVIEW -> {
                    run.mismatched++;
                    run.manualReview++;
                    cases.open(t.id, v.reason());
                    t.reconciliationStatus = Types.ReconciliationStatus.MANUAL_REVIEW;
                }
                case AWAITING -> t.reconciliationStatus = Types.ReconciliationStatus.NOT_RUN;
            }
            Result r = new Result();
            r.runId = run.id;
            r.transactionId = t.id;
            r.outcome = v.outcome();
            r.reason = v.reason();
            results.save(r);
        }
        run.completedAt = Instant.now();
        return run;
    }

    @GetMapping("/runs")
    public List<Run> list() {
        return runs.findTop20ByOrderByIdDesc();
    }

    @GetMapping("/runs/{id}")
    public RunDetail get(@PathVariable Long id) {
        Run run = runs.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Run not found"));
        return new RunDetail(run, results.findByRunIdOrderByTransactionId(id));
    }
}
