package com.paytrace.recon;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RunRepository extends JpaRepository<Run, Long> {
    List<Run> findTop20ByOrderByIdDesc();
}
