package com.paytrace.audit;

import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class ReportController {
    private final JdbcClient db;

    public ReportController(JdbcClient db) {
        this.db = db;
    }

    @GetMapping("/audit-logs")
    List<Map<String, Object>> audit() {
        return db.sql("""
                select id as "id", username as "username", action as "action", entity as "entity",
                  previous_state as "before", new_state as "after",
                  correlation_id as "correlationId", created_at as "at"
                from audit_logs order by id desc limit 200""").query().listOfRows();
    }

    @GetMapping("/reports")
    Map<String, Object> reports() {
        var methods = db.sql("""
                select method as "method", count(*) as "total",
                  sum(case when status = 'SUCCESS' then 1 else 0 end) as "successful",
                  sum(case when currency = 'INR' then amount else 0 end) as "inrAmount"
                from transactions group by method order by method""").query().listOfRows();
        var runs = db.sql("""
                select id as "run", round(100.0 * matched / nullif(total, 0), 1) as "matchedPercent"
                from (select * from reconciliation_runs order by id desc limit 20) r order by id""")
                .query().listOfRows();
        return Map.of("methods", methods, "runs", runs);
    }
}
