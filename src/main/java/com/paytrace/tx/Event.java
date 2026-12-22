package com.paytrace.tx;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.Instant;

@Embeddable
public class Event {
    public String detail;
    @Column(name = "occurred_at") public Instant occurredAt;

    public Event() {}
    public Event(String detail, Instant occurredAt) {
        this.detail = detail;
        this.occurredAt = occurredAt;
    }
}
