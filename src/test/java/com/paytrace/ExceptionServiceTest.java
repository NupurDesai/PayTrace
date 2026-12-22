
package com.paytrace;

import static org.junit.jupiter.api.Assertions.*;
import com.paytrace.audit.AuditService;
import com.paytrace.ops.ExceptionService;
import com.paytrace.tx.Dtos;
import com.paytrace.tx.TransactionService;
import com.paytrace.tx.Types;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@TestPropertySource(locations = "classpath:config/application.properties")
class ExceptionServiceTest {

    @Autowired
    ExceptionService exceptions;
@Autowired
AuditService audit;

@Autowired
TransactionTemplate transactionTemplate;

    @Autowired
    TransactionService transactions;

    private Long createTransaction() {
        String id = UUID.randomUUID().toString();

        Dtos.Create request = new Dtos.Create(
                "EX-" + id,
                "MERCHANT-1",
                "CUSTOMER-1",
                new BigDecimal("499.00"),
                "INR",
                Types.Method.UPI,
                Types.SourceStatus.SUCCESS,
                Types.SourceStatus.SUCCESS,
                Types.SourceStatus.FAILED
        );

        return transactions.create("exception-test-" + id, request)
                .transaction().id();
    }

    private long countCases(Long transactionId, String description) {
        return exceptions.list().stream()
                .filter(c -> c.transactionId().equals(transactionId))
                .filter(c -> c.description().equals(description))
                .count();
    }

    @Test
    void openingSameActiveExceptionTwiceCreatesOnlyOneCase() {
        Long id = createTransaction();
        String reason = "Status mismatch. Bank SUCCESS, gateway FAILED";

        exceptions.open(id, reason);
        exceptions.open(id, reason);

        assertEquals(1, countCases(id, reason));
    }

    @Test
    void differentProblemsCreateSeparateExceptions() {
        Long id = createTransaction();

        String first = "Status mismatch. Bank SUCCESS, gateway FAILED";
        String second = "Delayed confirmation. Merchant PENDING";

        exceptions.open(id, first);
        exceptions.open(id, second);

        assertEquals(1, countCases(id, first));
        assertEquals(1, countCases(id, second));
    }

    @Test
    void resolvedExceptionAllowsNewCaseForSameProblem() {
        Long id = createTransaction();
        String reason = "Status mismatch. Bank SUCCESS, gateway FAILED";

        exceptions.open(id, reason);

        var original = exceptions.list().stream()
                .filter(c -> c.transactionId().equals(id))
                .filter(c -> c.description().equals(reason))
                .findFirst()
                .orElseThrow();

        exceptions.move(original.id(), "tester", false, "INVESTIGATING", null);
        exceptions.move(original.id(), "tester", false, "PENDING_APPROVAL",
                "Verified transaction records");
        exceptions.move(original.id(), "manager", true, "RESOLVED",
                "Issue resolved after verification");

        exceptions.open(id, reason);

        var matching = exceptions.list().stream()
                .filter(c -> c.transactionId().equals(id))
                .filter(c -> c.description().equals(reason))
                .toList();

        assertEquals(2, matching.size());
        assertTrue(matching.stream().anyMatch(c -> c.status().equals("RESOLVED")));
        assertTrue(matching.stream().anyMatch(c -> c.status().equals("OPEN")));
    }

    @Test
    void concurrentDuplicateRequestsCreateOnlyOneActiveCase() throws Exception {
        Long id = createTransaction();
        String reason = "Status mismatch. Bank SUCCESS, gateway FAILED";

        int workers = 10;
        CountDownLatch ready = new CountDownLatch(workers);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(workers);

        try {
            List<java.util.concurrent.Future<?>> futures = new ArrayList<>();

            for (int i = 0; i < workers; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    exceptions.open(id, reason);
                    return null;
                }));
            }

            ready.await();
            start.countDown();

            for (var future : futures) {
                future.get();
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, countCases(id, reason));
    }


@Test
void auditFailureRollsBackExceptionCreation() {
    Long id = createTransaction();
    String reason = "Status mismatch. Bank SUCCESS, gateway FAILED";

    assertThrows(RuntimeException.class, () ->
            transactionTemplate.execute(status -> {
                exceptions.open(id, reason);

                audit.record(
                        "this-username-is-deliberately-longer-than-forty-characters",
                        "TEST",
                        "transaction " + id,
                        null,
                        "Testing transaction rollback"
                );

                return null;
            })
    );

    assertEquals(0, countCases(id, reason));
}

}
