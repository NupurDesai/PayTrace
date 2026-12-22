package com.paytrace.tx;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class Dtos {
    /** A null source status means that system has no record. */
    public record Create(
            @NotBlank @Size(max = 64) String externalRef,
            @NotBlank @Size(max = 64) String merchantRef,
            @NotBlank @Size(max = 64) String customerRef,
            @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
            @NotNull @Pattern(regexp = "INR|USD|EUR") String currency,
            @NotNull Types.Method method,
            Types.SourceStatus bankStatus,
            Types.SourceStatus gatewayStatus,
            Types.SourceStatus merchantStatus) {}

    public record Summary(Long id, String externalRef, BigDecimal amount, String currency,
            Types.Method method, Types.Status status,
            Types.ReconciliationStatus reconciliationStatus, Instant createdAt) {}

    public record Record(Types.Source source, Types.SourceStatus status, BigDecimal amount, String currency) {}
    public record Detail(Summary transaction, String merchantRef, String customerRef, List<Record> records) {}
    public record TimelineEntry(String detail, Instant occurredAt) {}
    public record PageResult(List<Summary> items, int page, int size, long total) {}
}
