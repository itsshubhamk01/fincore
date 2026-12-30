CREATE TABLE transfer_requests (
    owner_id uuid NOT NULL REFERENCES users(id),
    idempotency_key varchar(100) NOT NULL,
    request_hash char(64) NOT NULL,
    transfer_id uuid NOT NULL UNIQUE REFERENCES transfers(id) DEFERRABLE INITIALLY DEFERRED,
    PRIMARY KEY (owner_id, idempotency_key)
);

-- Preserve Bronze ledger history. The earliest committed response owns each legacy key.
INSERT INTO transfer_requests (owner_id, idempotency_key, request_hash, transfer_id)
SELECT DISTINCT ON (owner_id, idempotency_key)
    owner_id, idempotency_key,
    encode(sha256(convert_to(concat_ws('|', 'transfer', source_id, destination_id, amount, currency), 'UTF8')), 'hex'),
    id
FROM transfers
ORDER BY owner_id, idempotency_key, created_at, id;
