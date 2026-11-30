-- =============================================================================
-- StockFlow - Database Migration V9: Chapa gateway refund lifecycle
-- Target Engine: PostgreSQL 14+
--
-- Separate outgoing customer-refund workflow. Never modifies the original
-- captured payment. Applied on top of V8; fresh databases apply V1..V9.
-- =============================================================================

CREATE TABLE IF NOT EXISTS chapa_refunds (
    id                       BIGSERIAL PRIMARY KEY,
    chapa_transaction_id     BIGINT NOT NULL REFERENCES chapa_transactions(id),
    tx_ref                   VARCHAR(64) NOT NULL,
    payment_id               BIGINT NOT NULL REFERENCES payments(id),
    sale_order_id            BIGINT NOT NULL REFERENCES sale_orders(id),
    customer_id              BIGINT REFERENCES customers(id),
    tenant_id                VARCHAR(100) NOT NULL DEFAULT 'default',
    branch                   VARCHAR(120),

    amount                   NUMERIC(15,2) NOT NULL CONSTRAINT chk_chapa_refund_amount CHECK (amount > 0),
    currency                 VARCHAR(3) NOT NULL DEFAULT 'ETB'
                             CONSTRAINT chk_chapa_refund_currency CHECK (currency = 'ETB'),
    reason                   VARCHAR(500),

    -- REQUESTED -> INITIATED -> COMPLETED | FAILED | REVERSED
    status                   VARCHAR(20) NOT NULL DEFAULT 'REQUESTED'
                             CONSTRAINT chk_chapa_refund_status CHECK (
                                 status IN ('REQUESTED','INITIATED','COMPLETED','FAILED','REVERSED','AMBIGUOUS')),

    -- Our unique refund request id, sent to Chapa as `reference`.
    idempotency_key          VARCHAR(200) NOT NULL,
    -- Chapa-issued refund id returned by POST /v1/refund/{reference}.
    chapa_refund_id          VARCHAR(200),
    -- Chapa reference of the ORIGINAL captured payment.
    original_chapa_reference VARCHAR(200),

    -- Ledger payment created exactly once when Chapa confirms `refunded`.
    refund_payment_id        BIGINT REFERENCES payments(id),

    initiated_at             TIMESTAMP,
    verification_attempts    INT NOT NULL DEFAULT 0,
    verified_at              TIMESTAMP,
    completed_at             TIMESTAMP,
    failure_reason           VARCHAR(500),
    actor                    VARCHAR(120),

    created_at               TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMP NOT NULL DEFAULT NOW(),
    version                  BIGINT NOT NULL DEFAULT 0
);

-- One active refund request per idempotency key per tenant.
CREATE UNIQUE INDEX IF NOT EXISTS uq_chapa_refund_idempotency
    ON chapa_refunds (tenant_id, idempotency_key);
-- One gateway refund id must not be recorded twice.
CREATE UNIQUE INDEX IF NOT EXISTS uq_chapa_refund_gateway_id
    ON chapa_refunds (chapa_refund_id) WHERE chapa_refund_id IS NOT NULL;
-- One completed ledger refund per Chapa refund row.
CREATE UNIQUE INDEX IF NOT EXISTS uq_chapa_refund_payment
    ON chapa_refunds (refund_payment_id) WHERE refund_payment_id IS NOT NULL;
-- Prevent duplicate COMPLETED gateway refunds for the same captured payment.
CREATE UNIQUE INDEX IF NOT EXISTS uq_chapa_refund_completed_payment
    ON chapa_refunds (payment_id) WHERE status = 'COMPLETED';

CREATE INDEX IF NOT EXISTS idx_chapa_refund_tx   ON chapa_refunds (chapa_transaction_id);
CREATE INDEX IF NOT EXISTS idx_chapa_refund_sale  ON chapa_refunds (sale_order_id);
CREATE INDEX IF NOT EXISTS idx_chapa_refund_tenant ON chapa_refunds (tenant_id);
