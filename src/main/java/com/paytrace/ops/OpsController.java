package com.paytrace.ops;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class OpsController {
    record Body(String text, String status) {}
    record Row(Long id, Long transactionId, String reference, BigDecimal expected, BigDecimal actual,
            LocalDate dueDate, LocalDate settledDate) {}
    record Settlement(Row row, String status, BigDecimal outstanding) {}

    private final ExceptionService cases;
    private final JdbcClient db;

    public OpsController(ExceptionService cases, JdbcClient db) {
        this.cases = cases;
        this.db = db;
    }

    @GetMapping("/exceptions")
    List<ExceptionService.Case> list() { return cases.list(); }

    @GetMapping("/exceptions/{id}/comments")
    List<ExceptionService.Comment> history(@PathVariable Long id) { return cases.history(id); }

    @PostMapping("/exceptions/{id}/comments")
    void comment(@PathVariable Long id, @RequestBody Body b, Authentication a) {
        cases.comment(id, a.getName(), b.text());
    }

    @PostMapping("/exceptions/{id}/assign")
    void assign(@PathVariable Long id, @RequestBody Body b, Authentication a) {
        cases.assign(id, a.getName(), b.text());
    }

    @PatchMapping("/exceptions/{id}/status")
    void move(@PathVariable Long id, @RequestBody Body b, Authentication a) {
        boolean manager = a.getAuthorities().stream().anyMatch(g ->
                g.getAuthority().equals("ROLE_ADMIN") || g.getAuthority().equals("ROLE_OPERATIONS_MANAGER"));
        cases.move(id, a.getName(), manager, String.valueOf(b.status()), b.text());
    }

    @GetMapping("/settlements")
    List<Settlement> settlements() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        return db.sql("select * from settlements order by due_date desc, id desc").query(Row.class).list()
                .stream().map(r -> new Settlement(r, status(r, today),
                        r.expected().subtract(r.actual() == null ? BigDecimal.ZERO : r.actual())))
                .toList();
    }

    private static String status(Row r, LocalDate today) {
        if (r.actual() == null) {
            if (!today.isAfter(r.dueDate())) return "PENDING";
            return today.isAfter(r.dueDate().plusDays(3)) ? "MISSING" : "DELAYED";
        }
        int diff = r.actual().compareTo(r.expected());
        if (diff < 0) return "UNDER_SETTLED";
        if (diff > 0) return "OVER_SETTLED";
        return r.settledDate().isAfter(r.dueDate()) ? "SETTLED_LATE" : "SETTLED";
    }
}
