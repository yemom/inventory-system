-- Identifiers that belong to a business are unique inside that organization,
-- not across every StockFlow customer. Login identities remain globally unique.

DO $$
DECLARE
    item RECORD;
    constraint_name TEXT;
BEGIN
    FOR item IN
        SELECT * FROM (VALUES
            ('products', 'sku'),
            ('warehouses', 'name'),
            ('customers', 'customer_number'),
            ('suppliers', 'supplier_number'),
            ('purchase_orders', 'order_number'),
            ('sale_orders', 'order_number'),
            ('sale_orders', 'idempotency_key'),
            ('return_orders', 'return_number'),
            ('accounts', 'code'),
            ('journal_entries', 'entry_number'),
            ('users', 'employee_id')
        ) AS scoped(table_name, column_name)
    LOOP
        FOR constraint_name IN
            SELECT c.conname
            FROM pg_constraint c
            JOIN pg_class t ON t.oid = c.conrelid
            JOIN pg_namespace n ON n.oid = t.relnamespace
            JOIN pg_attribute a ON a.attrelid = t.oid AND a.attnum = ANY(c.conkey)
            WHERE c.contype = 'u'
              AND n.nspname = current_schema()
              AND t.relname = item.table_name
              AND a.attname = item.column_name
              AND cardinality(c.conkey) = 1
        LOOP
            EXECUTE format('ALTER TABLE %I DROP CONSTRAINT %I', item.table_name, constraint_name);
        END LOOP;
    END LOOP;
END $$;

ALTER TABLE products ADD CONSTRAINT uk_products_tenant_sku UNIQUE (tenant_id, sku);
ALTER TABLE warehouses ADD CONSTRAINT uk_warehouses_tenant_name UNIQUE (tenant_id, name);
ALTER TABLE customers ADD CONSTRAINT uk_customers_tenant_number UNIQUE (tenant_id, customer_number);
ALTER TABLE suppliers ADD CONSTRAINT uk_suppliers_tenant_number UNIQUE (tenant_id, supplier_number);
ALTER TABLE purchase_orders ADD CONSTRAINT uk_purchase_orders_tenant_number UNIQUE (tenant_id, order_number);
ALTER TABLE sale_orders ADD CONSTRAINT uk_sale_orders_tenant_number UNIQUE (tenant_id, order_number);
ALTER TABLE sale_orders ADD CONSTRAINT uk_sale_orders_tenant_idempotency UNIQUE (tenant_id, idempotency_key);
ALTER TABLE return_orders ADD CONSTRAINT uk_return_orders_tenant_number UNIQUE (tenant_id, return_number);
ALTER TABLE accounts ADD CONSTRAINT uk_accounts_tenant_code UNIQUE (tenant_id, code);
ALTER TABLE journal_entries ADD CONSTRAINT uk_journal_entries_tenant_number UNIQUE (tenant_id, entry_number);
ALTER TABLE users ADD CONSTRAINT uk_users_tenant_employee_id UNIQUE (tenant_id, employee_id);

ALTER TABLE tax_rules DROP CONSTRAINT IF EXISTS uk_tax_rule_version;
ALTER TABLE tax_rules ADD CONSTRAINT uk_tax_rule_version UNIQUE (tenant_id, code, effective_from);
ALTER TABLE payroll_periods DROP CONSTRAINT IF EXISTS uk_payroll_period_month;
ALTER TABLE payroll_periods ADD CONSTRAINT uk_payroll_period_month UNIQUE (tenant_id, period_year, period_month);
ALTER TABLE payroll_items DROP CONSTRAINT IF EXISTS uk_payroll_item_period_user;
ALTER TABLE payroll_items ADD CONSTRAINT uk_payroll_item_period_user UNIQUE (tenant_id, payroll_period_id, user_id);

DROP INDEX IF EXISTS uk_journal_entries_source;
CREATE UNIQUE INDEX uk_journal_entries_source
    ON journal_entries (tenant_id, source_type, source_id)
    WHERE source_id IS NOT NULL AND source_type <> 'MANUAL';
