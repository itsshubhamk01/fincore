package com.portfolio.fincore.operations;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class BankMetrics {
    private final MeterRegistry metrics;

    BankMetrics(MeterRegistry metrics, JdbcTemplate jdbc) {
        this.metrics = metrics;
        Gauge.builder("fincore.outbox.oldest.seconds", jdbc, connection -> value(connection, """
            SELECT COALESCE(EXTRACT(epoch FROM (CURRENT_TIMESTAMP - min(created_at))), 0)
            FROM outbox_events WHERE published_at IS NULL
            """)).register(metrics);
        for (String status : java.util.List.of("COMPLETED", "REJECTED")) {
            Gauge.builder("fincore.transfers.persisted", jdbc, connection -> value(connection,
                "SELECT count(*) FROM transfers WHERE status = '" + status + "'")).tag("status", status).register(metrics);
        }
        Gauge.builder("fincore.reconciliation.breaches", jdbc, connection -> value(connection, """
            SELECT count(*) FROM (
              SELECT t.id FROM transfers t LEFT JOIN ledger_entries e ON e.transfer_id = t.id
              GROUP BY t.id HAVING
                (t.status = 'COMPLETED' AND
                    (count(e.id) <> 2
                     OR count(*) FILTER (WHERE e.side = 'DEBIT' AND e.account_id = t.source_id AND e.amount = t.amount) <> 1
                     OR count(*) FILTER (WHERE e.side = 'CREDIT' AND e.account_id = t.destination_id AND e.amount = t.amount) <> 1))
                OR (t.status = 'REJECTED' AND count(e.id) <> 0)
            ) breaches
            """)).register(metrics);
    }

    public void duplicate(boolean conflict) {
        metrics.counter("fincore.transfer.duplicate.requests", "result", conflict ? "conflict" : "replay").increment();
    }

    private static double value(JdbcTemplate jdbc, String statement) {
        Double value = jdbc.queryForObject(statement, Double.class);
        return value == null ? Double.NaN : value;
    }
}
