
package com.paytrace.recon;

import com.paytrace.audit.AuditService;
import com.paytrace.ops.ExceptionService;
import com.paytrace.tx.*;
import jakarta.persistence.EntityManager;
import java.security.Principal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.PlatformTransactionManager;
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
    private final EntityManager entityManager;
    private final Duration delay;
    private final ExceptionService cases;
    private final AuditService audit;
    private final int batchSize;

    public ReconciliationController(
            TransactionRepository transactions,
            RunRepository runs,
            ResultRepository results,
            PlatformTransactionManager transactionManager,
            EntityManager entityManager,
            ExceptionService cases,
            AuditService audit,
            @Value("${reconciliation.delay-minutes:30}") long delayMinutes,
            @Value("${reconciliation.batch-size:200}") int batchSize) {

        this.transactions = transactions;
        this.runs = runs;
        this.results = results;
        this.entityManager = entityManager;
        this.cases = cases;
        this.audit = audit;
        this.delay = Duration.ofMinutes(delayMinutes);

        if (batchSize <= 0) {
            throw new IllegalArgumentException(
                    "Reconciliation batch size must be greater than zero");
        }

        this.batchSize = batchSize;

        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setIsolationLevel(
                TransactionDefinition.ISOLATION_REPEATABLE_READ);
    }

    /** One reconciliation run at a time per application instance. */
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

            audit.record(
                    user,
                    "RECONCILIATION",
                    "run " + run.id,
                    null,
                    run.matched + " matched, "
                            + run.manualReview + " for review");

            return run;
        });
    }

    private Run reconcile(String user) {

        Run run = new Run();
        run.startedAt = Instant.now();
        run.completedAt = run.startedAt;
        run.triggeredBy = user;
        run = runs.save(run);

        // Capture the transaction ID boundary for this run.
        Long maxId = transactions.findMaxTransactionId();

        // One detector for the entire run, not one per batch.
        DuplicateDetector duplicateDetector = new DuplicateDetector();

        var pageable = PageRequest.of(0, batchSize);

        List<Transaction> batch =
                transactions.findFirstReconciliationBatch(maxId, pageable);

        Instant lastCreatedAt = null;
        Long lastId = null;

        while (!batch.isEmpty()) {

            for (Transaction transaction : batch) {

                boolean duplicate =
                        duplicateDetector.isDuplicate(transaction);

                Rules.Verdict verdict = Rules.evaluate(
                        transaction,
                        duplicate,
                        run.startedAt,
                        delay);

                run.total++;

                if (verdict.missing()) {
                    run.missing++;
                }

                switch (verdict.outcome()) {

                    case MATCHED -> {
                        run.matched++;
                        transaction.reconciliationStatus =
                                Types.ReconciliationStatus.MATCHED;
                    }

                    case AUTO_RESOLVED -> {
                        run.mismatched++;
                        run.autoResolved++;
                        transaction.reconciliationStatus =
                                Types.ReconciliationStatus.AUTO_RESOLVED;
                    }

                    case MANUAL_REVIEW -> {
                        run.mismatched++;
                        run.manualReview++;

                        cases.open(
                                transaction.id,
                                verdict.reason());

                        transaction.reconciliationStatus =
                                Types.ReconciliationStatus.MANUAL_REVIEW;
                    }

                    case AWAITING -> {
                        transaction.reconciliationStatus =
                                Types.ReconciliationStatus.NOT_RUN;
                    }
                }

                Result result = new Result();
                result.runId = run.id;
                result.transactionId = transaction.id;
                result.outcome = verdict.outcome();
                result.reason = verdict.reason();

                results.save(result);
            }

            // Save the cursor before clearing managed entities.
            Transaction last = batch.get(batch.size() - 1);
            lastCreatedAt = last.createdAt;
            lastId = last.id;

            // Persist this batch inside the current transaction,
            // then detach entities to control memory usage.
            entityManager.flush();
            entityManager.clear();

            batch = transactions.findNextReconciliationBatch(
                    maxId,
                    lastCreatedAt,
                    lastId,
                    pageable);
        }

        run.completedAt = Instant.now();

        // The original Run may have been detached by clear().
        return runs.save(run);
    }

    @GetMapping("/runs")
    public List<Run> list() {
        return runs.findTop20ByOrderByIdDesc();
    }

    @GetMapping("/runs/{id}")
    public RunDetail get(@PathVariable Long id) {
        Run run = runs.findById(id).orElseThrow(() ->
                new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Run not found"));

        return new RunDetail(
                run,
                results.findByRunIdOrderByTransactionId(id));
    }
}
