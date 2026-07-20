CREATE TABLE merchants (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    active BOOLEAN NOT NULL,
    maximum_transaction_amount NUMERIC(14, 2) NOT NULL CHECK (maximum_transaction_amount > 0),
    currency VARCHAR(3) NOT NULL CHECK (currency IN ('PEN', 'USD'))
);

CREATE TABLE payments (
    id UUID PRIMARY KEY,
    merchant_id UUID NOT NULL REFERENCES merchants(id),
    idempotency_key VARCHAR(80) NOT NULL,
    authorized_amount NUMERIC(14, 2) NOT NULL CHECK (authorized_amount > 0),
    currency VARCHAR(3) NOT NULL CHECK (currency IN ('PEN', 'USD')),
    captured_amount NUMERIC(14, 2) NOT NULL DEFAULT 0 CHECK (captured_amount >= 0),
    payment_method_type VARCHAR(30) NOT NULL,
    payment_token VARCHAR(128) NOT NULL,
    payment_last4 VARCHAR(4) NOT NULL,
    status VARCHAR(30) NOT NULL,
    authorization_code VARCHAR(32),
    decline_code VARCHAR(50),
    decline_message VARCHAR(200),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_payments_merchant_idempotency UNIQUE (merchant_id, idempotency_key),
    CONSTRAINT ck_payments_capture_limit CHECK (captured_amount <= authorized_amount)
);

CREATE INDEX idx_payments_merchant_created_at ON payments (merchant_id, created_at DESC);

CREATE TABLE payment_attempts (
    id UUID PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payments(id) ON DELETE CASCADE,
    idempotency_key VARCHAR(80) NOT NULL,
    type VARCHAR(20) NOT NULL,
    outcome VARCHAR(20) NOT NULL,
    amount NUMERIC(14, 2) NOT NULL CHECK (amount > 0),
    currency VARCHAR(3) NOT NULL,
    gateway_reference VARCHAR(80) NOT NULL,
    decline_code VARCHAR(50),
    decline_message VARCHAR(200),
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_payment_attempt_idempotency UNIQUE (payment_id, type, idempotency_key)
);

CREATE INDEX idx_payment_attempts_payment ON payment_attempts (payment_id, occurred_at);
