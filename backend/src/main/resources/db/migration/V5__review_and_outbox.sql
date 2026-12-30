ALTER TABLE transfers ADD COLUMN reversal_of uuid REFERENCES transfers(id);
ALTER TABLE transfers ADD COLUMN reversal_reason varchar(300);
ALTER TABLE transfers ADD CHECK ((reversal_of IS NULL) = (reversal_reason IS NULL));
CREATE UNIQUE INDEX one_reversal_per_transfer ON transfers (reversal_of) WHERE reversal_of IS NOT NULL;

CREATE TABLE outbox_events (
    id uuid PRIMARY KEY,
    aggregate_id uuid NOT NULL REFERENCES transfers(id),
    type varchar(40) NOT NULL,
    payload jsonb NOT NULL,
    created_at timestamptz NOT NULL,
    published_at timestamptz
);
CREATE INDEX pending_outbox ON outbox_events (created_at, id) WHERE published_at IS NULL;
CREATE TABLE consumed_events (id uuid PRIMARY KEY, processed_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP);
CREATE TABLE audit_events (
    id uuid PRIMARY KEY,
    actor_id uuid REFERENCES users(id),
    action varchar(40) NOT NULL,
    object_id uuid NOT NULL,
    occurred_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX audit_object_idx ON audit_events (object_id, occurred_at DESC);
CREATE TABLE risk_flags (
    id uuid PRIMARY KEY,
    transfer_id uuid NOT NULL REFERENCES transfers(id),
    rule_code varchar(40) NOT NULL,
    review_status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK (review_status IN ('PENDING', 'REVIEWED')),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (transfer_id, rule_code)
);
CREATE INDEX risk_queue_idx ON risk_flags (review_status, created_at DESC, id);
