package com.portfolio.fincore.operations;

import com.portfolio.fincore.common.ApiException;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
@SecurityRequirement(name = "bearerAuth")
class ReviewController {
    record Risk(UUID id, UUID transferId, String ruleCode, String reviewStatus, Instant createdAt) {}
    record Audit(UUID id, UUID actorId, String action, UUID objectId, Instant occurredAt) {}
    record Page<T>(List<T> items, boolean hasNext) {}
    private final JdbcTemplate jdbc;

    ReviewController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @GetMapping("/risk-flags")
    Page<Risk> risks(@RequestParam(defaultValue = "PENDING") String status, @RequestParam(defaultValue = "0") int page,
                     @RequestParam(defaultValue = "20") int size) {
        validate(page, size);
        if (!List.of("PENDING", "REVIEWED", "ALL").contains(status)) throw invalid();
        var rows = jdbc.query("""
            SELECT * FROM risk_flags WHERE (? = 'ALL' OR review_status = ?)
            ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?
            """, (rs, row) -> new Risk(rs.getObject("id", UUID.class), rs.getObject("transfer_id", UUID.class),
            rs.getString("rule_code"), rs.getString("review_status"), rs.getTimestamp("created_at").toInstant()),
            status, status, size + 1, (long) page * size);
        return page(rows, size);
    }

    @PostMapping("/risk-flags/{id}/review")
    @Transactional
    Risk review(@AuthenticationPrincipal Jwt actor, @PathVariable UUID id) {
        int updated = jdbc.update("UPDATE risk_flags SET review_status = 'REVIEWED' WHERE id = ? AND review_status = 'PENDING'", id);
        var item = jdbc.query("""
            SELECT * FROM risk_flags WHERE id = ?
            """, (rs, row) -> new Risk(id, rs.getObject("transfer_id", UUID.class), rs.getString("rule_code"),
            rs.getString("review_status"), rs.getTimestamp("created_at").toInstant()), id)
            .stream().findFirst().orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Risk flag not found."));
        if (updated == 1) {
            jdbc.update("INSERT INTO audit_events (id,actor_id,action,object_id) VALUES (?,?,'RISK_REVIEWED',?)",
                UUID.randomUUID(), UUID.fromString(actor.getSubject()), item.transferId());
        }
        return item;
    }

    @GetMapping("/audit-events")
    Page<Audit> audit(@RequestParam(required = false) UUID objectId, @RequestParam(defaultValue = "0") int page,
                      @RequestParam(defaultValue = "20") int size) {
        validate(page, size);
        var rows = jdbc.query("""
            SELECT * FROM audit_events WHERE (CAST(? AS uuid) IS NULL OR object_id = ?)
            ORDER BY occurred_at DESC,id DESC LIMIT ? OFFSET ?
            """, (rs, row) -> new Audit(rs.getObject("id", UUID.class), rs.getObject("actor_id", UUID.class),
            rs.getString("action"), rs.getObject("object_id", UUID.class), rs.getTimestamp("occurred_at").toInstant()),
            objectId, objectId, size + 1, (long) page * size);
        return page(rows, size);
    }

    private void validate(int page, int size) {
        if (page < 0 || page > 100000 || size < 1 || size > 100) throw invalid();
    }

    private ApiException invalid() {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "Check the status and pagination filters.");
    }

    private <T> Page<T> page(List<T> rows, int size) {
        return new Page<>(rows.subList(0, Math.min(size, rows.size())), rows.size() > size);
    }
}
