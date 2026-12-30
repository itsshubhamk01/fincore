CREATE TABLE transfers (
    id uuid PRIMARY KEY,
    owner_id uuid NOT NULL REFERENCES users(id),
    source_id uuid NOT NULL REFERENCES accounts(id),
    destination_id uuid NOT NULL REFERENCES accounts(id),
    amount numeric(19, 2) NOT NULL CHECK (amount > 0),
    currency varchar(3) NOT NULL CHECK (currency = 'INR'),
    status varchar(12) NOT NULL CHECK (status IN ('COMPLETED', 'REJECTED')),
    rejection_code varchar(32),
    idempotency_key varchar(100) NOT NULL,
    created_at timestamptz NOT NULL,
    CHECK (source_id <> destination_id),
    CHECK ((status = 'REJECTED') = (rejection_code IS NOT NULL))
);
CREATE INDEX transfers_source_statement_idx ON transfers (source_id, created_at DESC, id DESC);
CREATE INDEX transfers_destination_statement_idx ON transfers (destination_id, created_at DESC, id DESC);

CREATE TABLE ledger_entries (
    id uuid PRIMARY KEY,
    transfer_id uuid NOT NULL REFERENCES transfers(id),
    account_id uuid NOT NULL REFERENCES accounts(id),
    side varchar(6) NOT NULL CHECK (side IN ('DEBIT', 'CREDIT')),
    amount numeric(19, 2) NOT NULL CHECK (amount > 0),
    created_at timestamptz NOT NULL,
    UNIQUE (transfer_id, side)
);
CREATE FUNCTION forbid_ledger_changes() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Ledger entries are append-only';
END;
$$;
CREATE TRIGGER ledger_append_only BEFORE UPDATE OR DELETE ON ledger_entries
    FOR EACH ROW EXECUTE FUNCTION forbid_ledger_changes();

CREATE SEQUENCE demo_account_number;
