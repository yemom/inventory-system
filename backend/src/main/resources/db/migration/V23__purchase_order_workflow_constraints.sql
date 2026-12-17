-- =============================================================================
-- StockFlow - V23: Purchase Order Approval & Receiving Integrity Constraints
-- Additive and forward-only; safe for clean and populated schemas.
-- =============================================================================

-- 1. Separate receiving / rejection / cancellation actors & timestamps from approval
ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS received_by_id BIGINT REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS received_at TIMESTAMP;
ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS rejected_by_id BIGINT REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS rejected_at TIMESTAMP;
ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS cancelled_by_id BIGINT REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS cancelled_at TIMESTAMP;

-- Backfill receiving metadata for historical received orders without altering approval timestamps
UPDATE purchase_orders
SET received_by_id = approved_by_id,
    received_at = approved_at
WHERE status IN ('RECEIVED', 'PARTIALLY_RECEIVED')
  AND received_at IS NULL
  AND approved_at IS NOT NULL;

-- 2. Normalize any unexpected legacy statuses safely before adding constraints
UPDATE purchase_orders
SET status = 'DRAFT'
WHERE status IS NULL
   OR status NOT IN ('DRAFT', 'PENDING_APPROVAL', 'ORDERED', 'PARTIALLY_RECEIVED', 'RECEIVED', 'REJECTED', 'CANCELLED', 'RETURNED');

-- 3. Enforce valid workflow statuses and line-item receiving bounds at the database level
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_purchase_orders_status') THEN
        ALTER TABLE purchase_orders ADD CONSTRAINT chk_purchase_orders_status CHECK (
            status IN ('DRAFT', 'PENDING_APPROVAL', 'ORDERED', 'PARTIALLY_RECEIVED', 'RECEIVED', 'REJECTED', 'CANCELLED', 'RETURNED')
        );
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_purchase_order_items_qty_received') THEN
        ALTER TABLE purchase_order_items ADD CONSTRAINT chk_purchase_order_items_qty_received CHECK (
            quantity_received IS NULL OR (quantity_received >= 0 AND quantity_received <= quantity)
        );
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_purchase_order_items_qty_returned') THEN
        ALTER TABLE purchase_order_items ADD CONSTRAINT chk_purchase_order_items_qty_returned CHECK (
            quantity_returned IS NULL OR quantity_returned >= 0
        );
    END IF;
END $$;

-- 4. Index for tenant-scoped status filtering
CREATE INDEX IF NOT EXISTS idx_purchase_orders_tenant_status
    ON purchase_orders (tenant_id, status, created_at DESC);
