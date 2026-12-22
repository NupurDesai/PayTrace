package com.paytrace.recon;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResultRepository extends JpaRepository<Result, Long> {
    List<Result> findByRunIdOrderByTransactionId(Long runId);
}
