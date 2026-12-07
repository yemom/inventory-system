-- Repair databases where landed_cost_total was created as nullable before
-- V18 was corrected. Keep V18 immutable so existing Flyway checksums validate.
UPDATE purchase_orders SET landed_cost_total = 0 WHERE landed_cost_total IS NULL;
ALTER TABLE purchase_orders ALTER COLUMN landed_cost_total SET DEFAULT 0;
ALTER TABLE purchase_orders ALTER COLUMN landed_cost_total SET NOT NULL;
