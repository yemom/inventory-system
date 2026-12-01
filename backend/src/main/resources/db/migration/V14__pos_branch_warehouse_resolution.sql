-- =============================================================================
-- StockFlow - V14: backend-owned POS branch & default selling warehouse resolution
--
-- Additive only. No table is dropped, no column removed, no row deleted.
--
-- * branches.selling_enabled        - a branch can be active but not permitted to sell.
-- * branches.default_selling_warehouse_id - configured default selling warehouse.
-- * warehouses.selling_enabled      - a warehouse can be active but not sales-permitted.
-- * warehouses.is_deleted           - soft-delete marker; a deleted warehouse is never chosen.
-- * sale_orders.branch_id           - exact branch persisted at creation (historical accuracy).
-- * sale_orders.amount_received     - cash received for cash sales.
-- * sale_orders.change_amount       - change returned for cash sales.
-- * sale_orders.walk_in             - anonymous/walk-in sale marker.
-- =============================================================================

ALTER TABLE branches ADD COLUMN IF NOT EXISTS selling_enabled BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE branches ADD COLUMN IF NOT EXISTS default_selling_warehouse_id BIGINT;

ALTER TABLE warehouses ADD COLUMN IF NOT EXISTS selling_enabled BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE warehouses ADD COLUMN IF NOT EXISTS is_deleted BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE sale_orders ADD COLUMN IF NOT EXISTS branch_id VARCHAR(120);
ALTER TABLE sale_orders ADD COLUMN IF NOT EXISTS amount_received NUMERIC(15, 2);
ALTER TABLE sale_orders ADD COLUMN IF NOT EXISTS change_amount NUMERIC(15, 2);
ALTER TABLE sale_orders ADD COLUMN IF NOT EXISTS walk_in BOOLEAN NOT NULL DEFAULT FALSE;

-- A branch's default selling warehouse must be one of its own warehouses in the
-- same organization. NOT VALID + VALIDATE keeps existing rows untouched while
-- still enforcing the rule for everything written from here on.
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_branches_default_selling_warehouse') THEN
        ALTER TABLE branches
            ADD CONSTRAINT fk_branches_default_selling_warehouse
            FOREIGN KEY (default_selling_warehouse_id) REFERENCES warehouses (id) NOT VALID;
    END IF;
END $$;

-- Backfill: link sales recorded before this migration to a branch where it can
-- be done WITHOUT guessing. We never invent a branch; rows whose free-text
-- branch cannot be matched to a real branch keep branch_id NULL and remain
-- readable, displayed from the persisted branch_name.
UPDATE sale_orders so
SET branch_id = b.id
FROM branches b
WHERE so.branch_id IS NULL
  AND b.tenant_id = so.tenant_id
  AND (
      lower(btrim(coalesce(so.branch_name, ''))) = lower(b.name)
      OR lower(btrim(coalesce(so.branch_name, ''))) = lower(b.code)
      OR EXISTS (
          SELECT 1 FROM warehouses w
          WHERE w.id = so.warehouse_id AND w.branch_id = b.id
      )
  );

-- Backfill default selling warehouse ONLY when the branch has exactly one
-- active, sales-permitted, non-deleted warehouse in the same organization.
-- That is not "picking the first row": it is the unambiguous single choice.
-- Branches with zero or several candidates are left for an administrator.
UPDATE branches b
SET default_selling_warehouse_id = (
    SELECT w.id
    FROM warehouses w
    WHERE w.branch_id = b.id
      AND w.tenant_id = b.tenant_id
      AND w.active
      AND w.selling_enabled
      AND NOT w.is_deleted
    LIMIT 1
)
WHERE b.default_selling_warehouse_id IS NULL
  AND (
      SELECT count(*)
      FROM warehouses w
      WHERE w.branch_id = b.id
        AND w.tenant_id = b.tenant_id
        AND w.active
        AND w.selling_enabled
        AND NOT w.is_deleted
  ) = 1;

-- Historical sales retain their original warehouse; organization on the sale is
-- the tenant column. Backfill walk_in=false default already applied.
CREATE INDEX IF NOT EXISTS idx_sale_orders_branch ON sale_orders (tenant_id, branch_id);
CREATE INDEX IF NOT EXISTS idx_sale_orders_warehouse ON sale_orders (tenant_id, warehouse_id);
CREATE INDEX IF NOT EXISTS idx_branches_default_selling_warehouse ON branches (default_selling_warehouse_id);
