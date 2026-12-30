CREATE TABLE users (
    id uuid PRIMARY KEY,
    email varchar(254) NOT NULL UNIQUE CHECK (email = lower(email)),
    password_hash varchar(100) NOT NULL,
    role varchar(20) NOT NULL CHECK (role IN ('CUSTOMER', 'REVIEWER', 'ADMIN')),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE accounts (
    id uuid PRIMARY KEY,
    owner_id uuid NOT NULL REFERENCES users(id),
    account_number varchar(16) NOT NULL UNIQUE CHECK (account_number ~ '^[0-9]{8,16}$'),
    currency varchar(3) NOT NULL CHECK (currency = 'INR'),
    available_balance numeric(19, 2) NOT NULL CHECK (available_balance >= 0),
    version bigint NOT NULL DEFAULT 0,
    status varchar(16) NOT NULL CHECK (status IN ('ACTIVE', 'FROZEN', 'CLOSED'))
);

CREATE INDEX accounts_owner_id_id_idx ON accounts (owner_id, id);
