package com.portfolio.fincore.transfers;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
class TransferRepository {
    private static final RowMapper<TransferView> TRANSFER = (rs, row) -> new TransferView(
        rs.getObject("id", UUID.class), rs.getObject("source_id", UUID.class),
        rs.getObject("destination_id", UUID.class), rs.getBigDecimal("amount").toPlainString(),
        rs.getString("currency"), rs.getString("status"), rs.getString("rejection_code"),
        rs.getTimestamp("created_at").toInstant(), rs.getObject("reversal_of", UUID.class), List.of());

    private final JdbcTemplate jdbc;

    TransferRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    record Account(UUID id, UUID owner, BigDecimal balance, String status, long version) {}

    private static final RowMapper<Account> ACCOUNT = (rs, row) -> new Account(
        rs.getObject("id", UUID.class), rs.getObject("owner_id", UUID.class),
        rs.getBigDecimal("available_balance"), rs.getString("status"), rs.getLong("version"));

    Optional<Account> account(UUID id) {
        return jdbc.query("SELECT * FROM accounts WHERE id = ?", ACCOUNT, id).stream().findFirst();
    }

    List<Account> lockAccounts(UUID source, UUID destination) {
        return jdbc.query("SELECT * FROM accounts WHERE id IN (?, ?) ORDER BY id FOR UPDATE", ACCOUNT, source, destination);
    }

    record ReservedRequest(String hash, UUID transferId) {}

    Optional<ReservedRequest> reserve(UUID owner, String key, String hash, UUID proposedId) {
        int inserted = jdbc.update("""
            INSERT INTO transfer_requests (owner_id, idempotency_key, request_hash, transfer_id)
            VALUES (?, ?, ?, ?) ON CONFLICT (owner_id, idempotency_key) DO NOTHING
            """, owner, key, hash, proposedId);
        if (inserted == 1) return Optional.empty();
        return Optional.ofNullable(jdbc.queryForObject("""
            SELECT request_hash, transfer_id FROM transfer_requests WHERE owner_id = ? AND idempotency_key = ?
            """, (rs, row) -> new ReservedRequest(rs.getString("request_hash"),
            rs.getObject("transfer_id", UUID.class)), owner, key));
    }

    boolean balance(Account account, BigDecimal balance) {
        return jdbc.update("""
            UPDATE accounts SET available_balance = ?, version = version + 1 WHERE id = ? AND version = ?
            """, balance, account.id(), account.version()) == 1;
    }

    void save(TransferView transfer, UUID owner, String key, String reason) {
        jdbc.update("""
            INSERT INTO transfers (id, owner_id, source_id, destination_id, amount, currency, status,
                                   rejection_code, idempotency_key, created_at, reversal_of, reversal_reason)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """, transfer.transferId(), owner, transfer.sourceId(), transfer.destinationId(),
            new BigDecimal(transfer.amount()), transfer.currency(), transfer.status(), transfer.rejectionCode(),
            key, Timestamp.from(transfer.createdAt()), transfer.reversalOf(), reason);
    }

    void append(UUID transferId, TransferView.Entry entry, Instant createdAt) {
        jdbc.update("""
            INSERT INTO ledger_entries (id, transfer_id, account_id, side, amount, created_at) VALUES (?, ?, ?, ?, ?, ?)
            """, UUID.randomUUID(), transferId, entry.accountId(), entry.side(), new BigDecimal(entry.amount()),
            Timestamp.from(createdAt));
    }

    Optional<TransferView> find(UUID id) {
        return jdbc.query("SELECT * FROM transfers WHERE id = ?", TRANSFER, id).stream().findFirst();
    }

    Optional<TransferView> lockTransfer(UUID id) {
        return jdbc.query("SELECT * FROM transfers WHERE id = ? FOR NO KEY UPDATE", TRANSFER, id).stream().findFirst();
    }

    boolean hasReversal(UUID id) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM transfers WHERE reversal_of = ?)", Boolean.class, id));
    }

    List<TransferView.Entry> entries(UUID id) {
        return jdbc.query("""
            SELECT account_id, side, amount FROM ledger_entries WHERE transfer_id = ? ORDER BY side DESC
            """, (rs, row) -> new TransferView.Entry(rs.getObject("account_id", UUID.class),
            rs.getString("side"), rs.getBigDecimal("amount").toPlainString()), id);
    }

    List<TransferView> statement(UUID account, Instant from, Instant through, int page, int count) {
        return jdbc.query("""
            SELECT * FROM transfers WHERE (source_id = ? OR destination_id = ?)
                AND created_at >= ? AND created_at < ?
            ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?
            """, TRANSFER, account, account, Timestamp.from(from), Timestamp.from(through), count + 1, (long) page * count);
    }
}
