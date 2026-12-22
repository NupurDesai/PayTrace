package com.paytrace.tx;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface TransactionRepository
        extends JpaRepository<Transaction, Long>, JpaSpecificationExecutor<Transaction> {
    Optional<Transaction> findByIdempotencyKey(String key);

    @Query("select t.status, count(t) from Transaction t group by t.status")
    List<Object[]> countByStatus();

    @Query("select coalesce(sum(t.amount), 0) from Transaction t where t.currency = 'INR'")
    BigDecimal inrTotal();

    @Query("select t.createdAt from Transaction t where t.createdAt >= ?1")
    List<Instant> createdSince(Instant from);
}
