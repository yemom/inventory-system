-- Warehouses created after V14 ran were not present during its singleton
-- backfill. Repeat that safe backfill now that existing bootstrap data exists.
-- Leave branches with zero or multiple eligible warehouses for an administrator.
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
