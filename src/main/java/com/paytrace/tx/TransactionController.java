package com.paytrace.tx;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {
    private final TransactionService service;

    public TransactionController(TransactionService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Dtos.Detail create(@RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String key,
                              @Valid @RequestBody Dtos.Create body) {
        return service.create(key, body);
    }

    @GetMapping
    public Dtos.PageResult search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Types.Status status,
            @RequestParam(required = false) Types.Method method,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) BigDecimal min,
            @RequestParam(required = false) BigDecimal max,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.search(q, status, method, from, to, min, max, pageable);
    }

    @GetMapping(value = "/export", produces = "text/csv")
    public String export(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Types.Status status,
            @RequestParam(required = false) Types.Method method,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) BigDecimal min,
            @RequestParam(required = false) BigDecimal max) {
        var page = org.springframework.data.domain.PageRequest.of(0, 5000, Sort.by("createdAt").descending());
        var csv = new StringBuilder("id,reference,amount,currency,method,status,created_at\n");
        for (var t : service.search(q, status, method, from, to, min, max, page).items()) {
            csv.append(t.id()).append(',').append(cell(t.externalRef())).append(',')
                    .append(t.amount().toPlainString()).append(',').append(t.currency()).append(',')
                    .append(t.method()).append(',').append(t.status()).append(',')
                    .append(t.createdAt()).append('\n');
        }
        return csv.toString();
    }

    /** Quotes the value and stops spreadsheets from running it as a formula. */
    private static String cell(String v) {
        if (v.matches("(?s)^[=+\\-@\t\r].*")) v = "'" + v;
        return '"' + v.replace("\"", "\"\"") + '"';
    }

    @GetMapping("/{id}")
    public Dtos.Detail get(@PathVariable Long id) {
        return service.get(id);
    }

    @GetMapping("/{id}/timeline")
    public List<Dtos.TimelineEntry> timeline(@PathVariable Long id) {
        return service.timeline(id);
    }
}
