package com.paytrace.recon;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "reconciliation_runs")
public class Run {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(name = "started_at") public Instant startedAt;
    @Column(name = "completed_at") public Instant completedAt;
    @Column(name = "triggered_by") public String triggeredBy;
    public int total, matched, mismatched, missing;
    @Column(name = "auto_resolved") public int autoResolved;
    @Column(name = "manual_review") public int manualReview;
}
