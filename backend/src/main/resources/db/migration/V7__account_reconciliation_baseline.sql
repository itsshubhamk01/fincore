-- Establish the opening amount for existing simulated accounts from the current ledger.
ALTER TABLE accounts ADD COLUMN opening_balance numeric(19, 2);

UPDATE accounts a SET opening_balance = a.available_balance - COALESCE((
    SELECT sum(CASE WHEN e.side = 'CREDIT' THEN e.amount ELSE -e.amount END)
    FROM ledger_entries e WHERE e.account_id = a.id
), 0);

ALTER TABLE accounts ALTER COLUMN opening_balance SET DEFAULT 0;
ALTER TABLE accounts ALTER COLUMN opening_balance SET NOT NULL;
CREATE INDEX ledger_account_idx ON ledger_entries (account_id);
