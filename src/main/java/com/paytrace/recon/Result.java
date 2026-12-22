package com.paytrace.recon;

import jakarta.persistence.*;

@Entity
@Table(name = "reconciliation_results")
public class Result {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(name = "run_id") public Long runId;
    @Column(name = "transaction_id") public Long transactionId;
    @Enumerated(EnumType.STRING) public Rules.Outcome outcome;
    public String reason;
}
