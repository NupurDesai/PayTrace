package com.paytrace.ops;

import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class ExceptionService {
    public record Case(Long id, Long transactionId, String severity, String description, String status,
            String assignee, String notes, OffsetDateTime createdAt, OffsetDateTime resolvedAt) {}
    public record Comment(String author, String body, OffsetDateTime createdAt) {}

    private static final Map<String, Set<String>> NEXT = Map.of(
            "OPEN", Set.of("INVESTIGATING"),
            "INVESTIGATING", Set.of("PENDING_APPROVAL"),
            "PENDING_APPROVAL", Set.of("INVESTIGATING", "RESOLVED"),
            "RESOLVED", Set.of("CLOSED"),
            "CLOSED", Set.of());

    public static boolean allowed(String from, String to) {
        return NEXT.getOrDefault(from, Set.of()).contains(to);
    }

    private final JdbcClient db;

    private final com.paytrace.audit.AuditService audit;

    public ExceptionService(JdbcClient db, com.paytrace.audit.AuditService audit) {
        this.db = db;
        this.audit = audit;
    }

    /** Opens one case per distinct problem, so reruns do not create copies. */
    /** Opens one active case per distinct problem. */
public void open(Long transactionId, String reason) {
    String severity = reason.startsWith("Status mismatch") ? "CRITICAL"
            : reason.startsWith("Delayed") ? "MEDIUM" : "HIGH";

    String text = reason.length() > 500
            ? reason.substring(0, 500)
            : reason;

    db.sql("""
            INSERT INTO exceptions
                (transaction_id, severity, description, status, created_at)
            VALUES (?, ?, ?, 'OPEN', ?)
            ON CONFLICT (transaction_id, description)
            WHERE status IN ('OPEN', 'INVESTIGATING', 'PENDING_APPROVAL')
            DO NOTHING
            """)
            .params(transactionId, severity, text, OffsetDateTime.now())
            .update();
}

    @Transactional(readOnly = true)
    public List<Case> list() {
        return db.sql("select * from exceptions order by id desc").query(Case.class).list();
    }

    @Transactional(readOnly = true)
    public List<Comment> history(Long id) {
        return db.sql("select author, body, created_at from exception_comments where exception_id = ? order by id")
                .param(id).query(Comment.class).list();
    }

    public void comment(Long id, String author, String body) {
        find(id);
        if (body == null || body.isBlank() || body.length() > 500) throw bad("Comment must be 1 to 500 characters");
        log(id, author, body);
    }

    public void assign(Long id, String user, String assignee) {
        find(id);
        long ok = db.sql("select count(*) from app_users where username = ? and role <> 'VIEWER'")
                .param(assignee).query(Long.class).single();
        if (ok == 0) throw bad("Unknown user, or a viewer");
        db.sql("update exceptions set assignee = ? where id = ?").params(assignee, id).update();
        log(id, user, "Assigned to " + assignee);
        audit.record(user, "ASSIGN", "exception " + id, null, assignee);
    }

    public void move(Long id, String user, boolean manager, String to, String notes) {
        Case c = find(id);
        if (!allowed(c.status(), to)) throw bad("Cannot move from " + c.status() + " to " + to);
        if ((to.equals("RESOLVED") || to.equals("CLOSED")) && !manager) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Manager approval needed");
        }
        String saved = notes == null || notes.isBlank() ? c.notes() : notes;
        if (to.equals("PENDING_APPROVAL") && saved == null) throw bad("Add resolution notes first");
        if (saved != null && saved.length() > 500) throw bad("Notes are too long");
        var resolved = to.equals("RESOLVED") ? OffsetDateTime.now() : c.resolvedAt();
        int changed = db.sql("update exceptions set status = ?, notes = ?, resolved_at = ? where id = ? and status = ?")
                .params(Arrays.asList(to, saved, resolved, id, c.status())).update();
        if (changed == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Case changed. Reload.");
        audit.record(user, "STATUS", "exception " + id, c.status(), to);
        log(id, user, c.status() + " to " + to + (notes == null || notes.isBlank() ? "" : ": " + notes));
    }

    private Case find(Long id) {
        return db.sql("select * from exceptions where id = ?").param(id).query(Case.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Case not found"));
    }

    private void log(Long id, String author, String body) {
        db.sql("insert into exception_comments(exception_id, author, body, created_at) values (?,?,?,?)")
                .params(id, author, body, OffsetDateTime.now()).update();
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
