package com.portfolio.fincore.operations;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class TransferEvents {
    record Completed(UUID eventId, UUID transferId, Instant timestamp) {}

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    TransferEvents(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(UUID actor, UUID transfer, String action, Instant time, boolean publish) {
        jdbc.update("INSERT INTO audit_events (id,actor_id,action,object_id,occurred_at) VALUES (?,?,?,?,?)",
            UUID.randomUUID(), actor, action, transfer, Timestamp.from(time));
        if (!publish) return;
        var event = new Completed(UUID.randomUUID(), transfer, time);
        try {
            jdbc.update("""
                INSERT INTO outbox_events (id,aggregate_id,type,payload,created_at)
                VALUES (?,?,'TransferCompleted',?::jsonb,?)
                """, event.eventId(), transfer, json.writeValueAsString(event), Timestamp.from(time));
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("Could not serialize transfer event", failure);
        }
    }

    @Transactional
    public void consume(String message) throws JsonProcessingException {
        var event = json.readValue(message, Completed.class);
        if (jdbc.update("INSERT INTO consumed_events (id) VALUES (?) ON CONFLICT DO NOTHING", event.eventId()) == 0) return;
        var amount = jdbc.queryForObject("SELECT amount FROM transfers WHERE id = ? AND status = 'COMPLETED'",
            BigDecimal.class, event.transferId());
        jdbc.update("INSERT INTO audit_events (id,action,object_id) VALUES (?,'TRANSFER_EVENT_CONSUMED',?)",
            UUID.randomUUID(), event.transferId());
        if (amount != null && amount.compareTo(new BigDecimal("100.00")) >= 0) {
            jdbc.update("""
                INSERT INTO risk_flags (id,transfer_id,rule_code) VALUES (?,?,'DEMO_AMOUNT_THRESHOLD')
                ON CONFLICT (transfer_id,rule_code) DO NOTHING
                """, UUID.randomUUID(), event.transferId());
        }
    }
}
