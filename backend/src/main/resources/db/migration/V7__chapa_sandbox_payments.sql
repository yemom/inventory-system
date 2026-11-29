-- =============================================================================
-- StockFlow - Database Migration V7: Official Chapa sandbox payment integration
-- Target Engine: PostgreSQL 14+
--
-- Adds a local, concurrency-safe record of every Chapa hosted-checkout
-- transaction. No secret keys or sensitive card/payment credentials are ever
-- stored. Only a COMPLETED transaction, after server-side verification against
-- Chapa's official verification API, may produce exactly one incoming CHAPA
-- payment in the existing `payments` ledger.
--
-- Fresh databases: applied after V1..V6.
-- Existing deployed databases: applied on top of the current schema; creates
-- nothing that already exists.
-- =============================================================================

CREATE TABLE IF NOT EXISTS chapa_transactions (
    id                          BIGSERIAL PRIMARY KEY,

    -- Server-generated unique, unpredictable Chapa transaction reference.
    tx_ref                      VARCHAR(64)  NOT NULL,

    -- Chapa-side reference once known (e.g. APxxxx), from verification/webhook.
    chapa_reference             VARCHAR(120),

    provider                    VARCHAR(32)  NOT NULL DEFAULT 'CHAPA',

    -- Controlled internal state machine:
    --   PENDING -> COMPLETED | FAILED | CANCELLED | EXPIRED ; UNKNOWN holding.
    status                      VARCHAR(16)  NOT NULL DEFAULT 'PENDING'
        CONSTRAINT chk_chapa_tx_status CHECK (
            status IN ('PENDING','COMPLETED','FAILED','CANCELLED','EXPIRED','UNKNOWN')),

    sale_order_id               BIGINT       NOT NULL
        REFERENCES sale_orders(id),
    sale_order_number           VARCHAR(64),

    customer_id                 BIGINT
        REFERENCES customers(id),

    -- Tenant/organization isolation.
    tenant_id                   VARCHAR(100) NOT NULL DEFAULT 'default',
    branch                      VARCHAR(120),

    amount                      NUMERIC(15,2) NOT NULL
        CONSTRAINT chk_chapa_tx_amount_positive CHECK (amount > 0),
    currency                    VARCHAR(3)   NOT NULL DEFAULT 'ETB'
        CONSTRAINT chk_chapa_tx_currency CHECK (currency = 'ETB'),

    -- Persisted hosted checkout URL returned by Chapa.
    checkout_url                VARCHAR(2048),

    -- CHAPA_MODE at initialization.
    mode                        VARCHAR(16)  NOT NULL DEFAULT 'sandbox',
    -- sandbox test mode / live mode as reported by Chapa, when verified.
    chapa_mode                  VARCHAR(16),

    initialized_at              TIMESTAMP,
    initialization_failed_at    TIMESTAMP,

    verified_at                 TIMESTAMP,
    last_verification_attempt_at TIMESTAMP,
    verification_attempts       INT          NOT NULL DEFAULT 0
        CONSTRAINT chk_chapa_tx_attempts CHECK (verification_attempts >= 0),

    -- Sanitized failure/verification error; never secrets or card data.
    failure_reason              VARCHAR(500),

    -- Internal payment created on settlement; exactly-once guard.
    payment_id                  BIGINT,

    actor                       VARCHAR(120),
    settled_by                  VARCHAR(120),
    settled_at                  TIMESTAMP,

    -- Webhook bookkeeping (idempotent processing).
    webhook_event_id            VARCHAR(200),
    webhook_status              VARCHAR(32),
    webhook_received_at         TIMESTAMP,
    webhook_processed_at        TIMESTAMP,

    idempotency_key             VARCHAR(200),

    created_at                  TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMP    NOT NULL DEFAULT NOW(),
    version                     BIGINT       NOT NULL DEFAULT 0
);

-- One transaction per unique server-generated reference.
CREATE UNIQUE INDEX IF NOT EXISTS uq_chapa_tx_ref ON chapa_transactions (tx_ref);

-- Exactly one local payment per Chapa transaction.
CREATE UNIQUE INDEX IF NOT EXISTS uq_chapa_tx_payment ON chapa_transactions (payment_id)
    WHERE payment_id IS NOT NULL;

-- Duplicate initialization protection via caller idempotency key.
CREATE UNIQUE INDEX IF NOT EXISTS uq_chapa_tx_idempotency
    ON chapa_transactions (idempotency_key)
    WHERE idempotency_key IS NOT NULL;

-- Unique webhook event ids (when the provider supplies them).
CREATE UNIQUE INDEX IF NOT EXISTS uq_chapa_tx_webhook_event ON chapa_transactions (webhook_event_id)
    WHERE webhook_event_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_chapa_tx_sale_order ON chapa_transactions (sale_order_id);
CREATE INDEX IF NOT EXISTS idx_chapa_tx_customer   ON chapa_transactions (customer_id);
CREATE INDEX IF NOT EXISTS idx_chapa_tx_status     ON chapa_transactions (status);
CREATE INDEX IF NOT EXISTS idx_chapa_tx_tenant     ON chapa_transactions (tenant_id);
CREATE INDEX IF NOT EXISTS idx_chapa_tx_sale_status ON chapa_transactions (sale_order_id, status);

-- FK to the existing payment ledger, added separately so the table creation
-- above stays trivially re-runnable.
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_chapa_tx_payment'
    ) THEN
        ALTER TABLE chapa_transactions
            ADD CONSTRAINT fk_chapa_tx_payment FOREIGN KEY (payment_id) REFERENCES payments(id);
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- Webhook event store: database-backed duplicate detection + processing audit.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS chapa_webhook_events (
    id              BIGSERIAL PRIMARY KEY,

    -- Deterministic event key (sha256 of the canonical event); unique.
    event_key       VARCHAR(128) NOT NULL,
    event_type      VARCHAR(100),
    tx_ref          VARCHAR(64),

    -- RECEIVED / PROCESSED / DUPLICATE / REJECTED / ERROR
    processing_status VARCHAR(32) NOT NULL DEFAULT 'RECEIVED',
    error           VARCHAR(500),

    -- Sanitized payload summary; never secrets, card data, or full customer PII.
    payload_summary VARCHAR(2000),

    received_at     TIMESTAMP    NOT NULL DEFAULT NOW(),
    processed_at    TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_chapa_webhook_event_key ON chapa_webhook_events (event_key);
CREATE INDEX IF NOT EXISTS idx_chapa_webhook_tx_ref ON chapa_webhook_events (tx_ref);
CREATE INDEX IF NOT EXISTS idx_chapa_webhook_status ON chapa_webhook_events (processing_status);
