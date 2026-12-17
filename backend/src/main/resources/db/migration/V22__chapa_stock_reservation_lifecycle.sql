-- =============================================================================
-- StockFlow - Database Migration V22: Chapa Temporary Stock Reservation Lifecycle
-- Target Engine: PostgreSQL 14+
--
-- Extends the existing `stock_reservations` table with lifecycle timestamps,
-- release reason/source, sale_order_item linkage, optimistic version, and
-- partial unique/index constraints so temporary Chapa stock reservations are
-- enforced atomically at the database level.
--
-- Also adds reconciliation tracking columns to `chapa_transactions` for late
-- verified payments arriving after a reservation has expired and stock is no
-- longer available (preventing silent negative inventory).
-- =============================================================================

ALTER TABLE stock_reservations
    ADD COLUMN IF NOT EXISTS sale_order_item_id BIGINT REFERENCES sale_order_items(id),
    ADD COLUMN IF NOT EXISTS expires_at         TIMESTAMP,
    ADD COLUMN IF NOT EXISTS consumed_at        TIMESTAMP,
    ADD COLUMN IF NOT EXISTS released_at        TIMESTAMP,
    ADD COLUMN IF NOT EXISTS release_reason     VARCHAR(255),
    ADD COLUMN IF NOT EXISTS release_source     VARCHAR(64),
    ADD COLUMN IF NOT EXISTS updated_at         TIMESTAMP DEFAULT NOW(),
    ADD COLUMN IF NOT EXISTS version            BIGINT NOT NULL DEFAULT 0;

UPDATE stock_reservations SET version = 0 WHERE version IS NULL;
UPDATE stock_reservations SET updated_at = created_at WHERE updated_at IS NULL;

-- Status and quantity integrity constraints
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_stock_res_status') THEN
        ALTER TABLE stock_reservations
            ADD CONSTRAINT chk_stock_res_status
            CHECK (status IN ('ACTIVE', 'CONSUMED', 'RELEASED', 'EXPIRED'));
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_stock_res_qty_positive') THEN
        ALTER TABLE stock_reservations
            ADD CONSTRAINT chk_stock_res_qty_positive
            CHECK (quantity > 0);
    END IF;
END $$;

-- Prevent reserving the same sale order item more than once simultaneously
CREATE UNIQUE INDEX IF NOT EXISTS uq_stock_res_active_order_item
    ON stock_reservations (sale_order_item_id)
    WHERE status = 'ACTIVE' AND sale_order_item_id IS NOT NULL;

-- Fast lookup of active reservations per tenant/product/warehouse (for availableStock)
CREATE INDEX IF NOT EXISTS idx_stock_res_active_prod_wh
    ON stock_reservations (tenant_id, product_id, warehouse_id)
    WHERE status = 'ACTIVE';

-- Fast sweep for expired active reservations
CREATE INDEX IF NOT EXISTS idx_stock_res_active_expiry
    ON stock_reservations (status, expires_at)
    WHERE status = 'ACTIVE';

-- Fast lookup by sale order and status
CREATE INDEX IF NOT EXISTS idx_stock_res_sale_order_status
    ON stock_reservations (sale_order_id, status);

-- Reconciliation tracking on chapa_transactions for late payment after expiry
ALTER TABLE chapa_transactions
    ADD COLUMN IF NOT EXISTS reconciliation_required BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS reconciliation_note     VARCHAR(500);

CREATE INDEX IF NOT EXISTS idx_chapa_tx_reconciliation
    ON chapa_transactions (tenant_id, reconciliation_required)
    WHERE reconciliation_required = TRUE;
