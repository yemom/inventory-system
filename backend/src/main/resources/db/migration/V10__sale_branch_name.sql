-- =============================================================================
-- StockFlow - Migration V10: record the selling branch on each sale.
-- Branch is resolved by the backend from the authenticated cashier's trusted
-- context at creation time; historical rows stay NULL and are displayed from
-- the existing createdBy/warehouse associations.
-- =============================================================================

ALTER TABLE sale_orders ADD COLUMN IF NOT EXISTS branch_name VARCHAR(120);

CREATE INDEX IF NOT EXISTS idx_sale_orders_branch_name ON sale_orders (branch_name);
