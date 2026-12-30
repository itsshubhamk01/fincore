\set ON_ERROR_STOP on
BEGIN TRANSACTION ISOLATION LEVEL REPEATABLE READ READ ONLY;
WITH transfer_checks AS (
    SELECT t.id
    FROM transfers t LEFT JOIN ledger_entries e ON e.transfer_id = t.id
    GROUP BY t.id
    HAVING (t.status = 'COMPLETED' AND (
        count(e.id) <> 2
        OR count(*) FILTER (WHERE e.side = 'DEBIT' AND e.account_id = t.source_id AND e.amount = t.amount) <> 1
        OR count(*) FILTER (WHERE e.side = 'CREDIT' AND e.account_id = t.destination_id AND e.amount = t.amount) <> 1))
        OR (t.status = 'REJECTED' AND count(e.id) <> 0)
), account_checks AS (
    SELECT a.id
    FROM accounts a LEFT JOIN ledger_entries e ON e.account_id = a.id
    GROUP BY a.id
    HAVING a.available_balance <> a.opening_balance +
        COALESCE(sum(CASE e.side WHEN 'CREDIT' THEN e.amount WHEN 'DEBIT' THEN -e.amount END), 0)
)
SELECT jsonb_pretty(jsonb_build_object(
    'schemaVersion', (SELECT max(version::integer) FROM flyway_schema_history WHERE success),
    'accounts', (SELECT count(*) FROM accounts),
    'transfers', (SELECT count(*) FROM transfers),
    'ledgerEntries', (SELECT count(*) FROM ledger_entries),
    'totalAvailable', (SELECT COALESCE(sum(available_balance), 0) FROM accounts),
    'totalOpening', (SELECT COALESCE(sum(opening_balance), 0) FROM accounts),
    'transferMismatches', (SELECT COALESCE(jsonb_agg(id ORDER BY id), '[]'::jsonb) FROM transfer_checks),
    'accountMismatches', (SELECT COALESCE(jsonb_agg(id ORDER BY id), '[]'::jsonb) FROM account_checks)
));
COMMIT;
