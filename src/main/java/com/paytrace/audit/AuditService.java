
package com.paytrace.audit;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The application only ever inserts and reads audit rows. */
@Service
public class AuditService {

    private final JdbcClient db;

    public AuditService(JdbcClient db) {
        this.db = db;
    }

    @Transactional
    public void record(String user, String action, String entity,
            String before, String after) {

        String id = Optional.ofNullable(MDC.get("correlationId"))
                .orElse(UUID.randomUUID().toString());

        db.sql("""
                INSERT INTO audit_logs
                    (username, action, entity, previous_state,
                     new_state, correlation_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """)
                .params(Arrays.asList(
                        user, action, entity, before, after,
                        id, OffsetDateTime.now()))
                .update();
    }
}
