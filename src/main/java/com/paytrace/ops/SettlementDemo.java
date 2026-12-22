package com.paytrace.ops;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Simulated settlements: expected is the amount less a 2% fee, due two days later. */
@Component
@Order(3)
public class SettlementDemo implements CommandLineRunner {
    private final JdbcClient db;

    public SettlementDemo(JdbcClient db) {
        this.db = db;
    }

    @Override
    public void run(String... args) {
        if (db.sql("select count(*) from settlements").query(Long.class).single() > 0) return;
        db.sql("""
                insert into settlements(transaction_id, reference, expected, due_date)
                select id, concat('STL-', id), round(amount * 0.98, 2), cast(created_at + interval '2' day as date)
                from transactions where status = 'SUCCESS'""").update();
        db.sql("update settlements set actual = expected, settled_date = due_date where due_date < current_date").update();
        db.sql("update settlements set actual = expected - 10 where actual is not null and mod(id, 5) = 1").update();
        db.sql("update settlements set actual = expected + 10 where actual is not null and mod(id, 5) = 2").update();
        db.sql("update settlements set actual = null, settled_date = null where mod(id, 5) = 3").update();
    }
}
