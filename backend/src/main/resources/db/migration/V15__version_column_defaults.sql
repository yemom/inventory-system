-- =============================================================================
-- StockFlow - V15: optimistic lock @Version column defaults and null backfill
--
-- Additive / idempotent only. Hibernate @Version Integer fields on products,
-- purchase_orders and sale_orders throw NullPointerException during updates if
-- existing rows have version IS NULL. Backfill NULL rows to 0 and set DEFAULT 0.
-- =============================================================================

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'products') THEN
        ALTER TABLE products ADD COLUMN IF NOT EXISTS version INTEGER DEFAULT 0;
        UPDATE products SET version = 0 WHERE version IS NULL;
        ALTER TABLE products ALTER COLUMN version SET DEFAULT 0;
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'purchase_orders') THEN
        ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS version INTEGER DEFAULT 0;
        UPDATE purchase_orders SET version = 0 WHERE version IS NULL;
        ALTER TABLE purchase_orders ALTER COLUMN version SET DEFAULT 0;
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'sale_orders') THEN
        ALTER TABLE sale_orders ADD COLUMN IF NOT EXISTS version INTEGER DEFAULT 0;
        UPDATE sale_orders SET version = 0 WHERE version IS NULL;
        ALTER TABLE sale_orders ALTER COLUMN version SET DEFAULT 0;
    END IF;
END $$;
