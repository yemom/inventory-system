-- =============================================================================
-- StockFlow - Database Migration V8: Chapa retry / idempotency lifecycle
-- Target Engine: PostgreSQL 14+
--
-- Existing applied migration V7 is NOT modified. Adds fields to support a
-- safe payment retry policy, ambiguous-initialization handling, pending
-- reservation expiry/recovery, and scoped idempotency uniqueness. Applied on
-- top of V7; fresh databases apply V1..V8.
-- =============================================================================

ALTER TABLE chapa_transactions
    ADD COLUMN IF NOT EXISTS init_amount_snapshot NUMERIC(15,2),
    ADD COLUMN IF NOT EXISTS initialization_ambiguous BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS provider_init_checked_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS reservation_expires_at TIMESTAMP;

-- Existing rows: snapshot the recorded amount for idempotent match checks.
UPDATE chapa_transactions SET init_amount_snapshot = amount WHERE init_amount_snapshot IS NULL;

-- ---------------------------------------------------------------------------
-- Idempotency uniqueness, SCOPED to tenant + sale + ACTIVE pending attempt.
-- A terminal/failed attempt does not permanently block a new deliberate
-- attempt with a fresh key, and identical concurrent requests cannot create
-- duplicates. Replaces the previous global-unique-on-key index.
-- ---------------------------------------------------------------------------
DROP INDEX IF EXISTS uq_chapa_tx_idempotency;

CREATE UNIQUE INDEX IF NOT EXISTS uq_chapa_tx_idempotency_active
    ON chapa_transactions (tenant_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL AND status = 'PENDING';

-- Pending reservations older than expiry are reclaimable; index for sweeper.
CREATE INDEX IF NOT EXISTS idx_chapa_tx_reservation_expiry
    ON chapa_transactions (status, reservation_expires_at);
