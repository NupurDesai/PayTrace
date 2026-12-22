package com.paytrace.tx;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "transactions")
public class Transaction {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(name = "external_ref") public String externalRef;
    @Column(name = "idempotency_key") public String idempotencyKey;
    @Column(name = "merchant_ref") public String merchantRef;
    @Column(name = "customer_ref") public String customerRef;
    public BigDecimal amount;
    public String currency;
    @Enumerated(EnumType.STRING) public Types.Method method;
    @Enumerated(EnumType.STRING) public Types.Status status;
    @Enumerated(EnumType.STRING) @Column(name = "reconciliation_status")
    public Types.ReconciliationStatus reconciliationStatus;
    @Column(name = "created_at") public Instant createdAt;

@ElementCollection
@CollectionTable(name = "source_records", joinColumns = @JoinColumn(name = "transaction_id"))
@org.hibernate.annotations.BatchSize(size = 100)
public List<SourceRecord> records = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "transaction_events", joinColumns = @JoinColumn(name = "transaction_id"))
    public List<Event> events = new ArrayList<>();
}
