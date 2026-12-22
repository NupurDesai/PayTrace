
package com.paytrace.tx;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository
        extends JpaRepository<Transaction, Long>, JpaSpecificationExecutor<Transaction> {

    Optional<Transaction> findByIdempotencyKey(String key);

    @Query("select t.status, count(t) from Transaction t group by t.status")
    List<Object[]> countByStatus();

    @Query("select coalesce(sum(t.amount), 0) from Transaction t where t.currency = 'INR'")
    BigDecimal inrTotal();

    @Query("SELECT COALESCE(MAX(t.id), 0) FROM Transaction t")
    Long findMaxTransactionId();

    @Query("select t.createdAt from Transaction t where t.createdAt >= ?1")
    List<Instant> createdSince(Instant from);

    // First batch, restricted to the run's maximum transaction ID.
    @Query("""
            SELECT t
            FROM Transaction t
            WHERE t.id <= :maxId
            ORDER BY t.createdAt ASC, t.id ASC
            """)
    List<Transaction> findFirstReconciliationBatch(
            @Param("maxId") Long maxId,
            Pageable pageable);

    // Continue chronologically after the previous batch's last transaction.
    @Query("""
            SELECT t
            FROM Transaction t
            WHERE t.id <= :maxId
              AND (
                  t.createdAt > :createdAt
                  OR (t.createdAt = :createdAt AND t.id > :id)
              )
            ORDER BY t.createdAt ASC, t.id ASC
            """)
    List<Transaction> findNextReconciliationBatch(
            @Param("maxId") Long maxId,
            @Param("createdAt") Instant createdAt,
            @Param("id") Long id,
            Pageable pageable);
}
