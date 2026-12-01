-- Additive foundation for shared-database tenant isolation. Existing rows are
-- assigned to the legacy/default organization so no operational data is lost.
CREATE TABLE IF NOT EXISTS organizations (
    tenant_id VARCHAR(100) PRIMARY KEY,
    name VARCHAR(180) NOT NULL,
    slug VARCHAR(80) NOT NULL UNIQUE,
    currency VARCHAR(3) NOT NULL DEFAULT 'ETB',
    timezone VARCHAR(80) NOT NULL DEFAULT 'Africa/Addis_Ababa',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

INSERT INTO organizations (tenant_id, name, slug)
VALUES ('default', 'Default Organization', 'default')
ON CONFLICT (tenant_id) DO NOTHING;

CREATE TABLE IF NOT EXISTS branches (
    id VARCHAR(120) PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL REFERENCES organizations(tenant_id),
    organization_tenant_id VARCHAR(100) NOT NULL REFERENCES organizations(tenant_id),
    code VARCHAR(40) NOT NULL,
    name VARCHAR(160) NOT NULL,
    address VARCHAR(255),
    phone VARCHAR(80),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_branch_tenant_code UNIQUE (tenant_id, code),
    CONSTRAINT ck_branch_org_tenant_match CHECK (tenant_id = organization_tenant_id)
);

INSERT INTO branches (id, tenant_id, organization_tenant_id, code, name)
VALUES ('default-main', 'default', 'default', 'MAIN', 'Main Branch')
ON CONFLICT (id) DO NOTHING;

ALTER TABLE warehouses ADD COLUMN IF NOT EXISTS branch_id VARCHAR(120);
ALTER TABLE users ADD COLUMN IF NOT EXISTS branch_id VARCHAR(120);

-- All tenant-owned tables already exist by V10 (V1, V4, and V5). The
-- default and NOT NULL keep old installations and newly inserted rows safe.
DO $$
DECLARE
    table_name TEXT;
    tenant_tables TEXT[] := ARRAY[
        'categories', 'products', 'warehouses', 'warehouse_stock', 'stock_movements',
        'customers', 'suppliers', 'purchase_orders', 'purchase_order_items',
        'sale_orders', 'sale_order_items', 'return_orders', 'return_order_items',
        'payments', 'expenses', 'audit_logs', 'ai_model_versions', 'ai_query_log',
        'chat_conversations', 'chat_messages', 'chat_customer_sessions',
        'chat_support_tickets', 'tax_rules', 'tax_receipts', 'payroll_profiles',
        'payroll_periods', 'payroll_items', 'accounts', 'journal_entries', 'journal_lines'
    ];
BEGIN
    UPDATE users SET tenant_id = 'default' WHERE tenant_id IS NULL OR btrim(tenant_id) = '';
    ALTER TABLE users ALTER COLUMN tenant_id SET DEFAULT 'default';
    ALTER TABLE users ALTER COLUMN tenant_id SET NOT NULL;

    FOREACH table_name IN ARRAY tenant_tables LOOP
        EXECUTE format('ALTER TABLE %I ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(100) DEFAULT ''default''', table_name);
        EXECUTE format('UPDATE %I SET tenant_id = ''default'' WHERE tenant_id IS NULL OR btrim(tenant_id) = ''''', table_name);
        EXECUTE format('ALTER TABLE %I ALTER COLUMN tenant_id SET DEFAULT ''default''', table_name);
        EXECUTE format('ALTER TABLE %I ALTER COLUMN tenant_id SET NOT NULL', table_name);
        EXECUTE format('CREATE INDEX IF NOT EXISTS %I ON %I (tenant_id)', 'idx_' || table_name || '_tenant', table_name);
    END LOOP;

    UPDATE warehouses SET branch_id = 'default-main'
    WHERE tenant_id = 'default' AND branch_id IS NULL;
    UPDATE users SET branch_id = 'default-main'
    WHERE tenant_id = 'default' AND branch_id IS NULL AND (branch IS NULL OR btrim(branch) = '');
END $$;

ALTER TABLE users
    ADD CONSTRAINT fk_users_organization_tenant FOREIGN KEY (tenant_id)
    REFERENCES organizations(tenant_id) NOT VALID;
ALTER TABLE users VALIDATE CONSTRAINT fk_users_organization_tenant;

ALTER TABLE warehouses
    ADD CONSTRAINT fk_warehouses_branch FOREIGN KEY (branch_id) REFERENCES branches(id) NOT VALID;
ALTER TABLE warehouses VALIDATE CONSTRAINT fk_warehouses_branch;
ALTER TABLE users
    ADD CONSTRAINT fk_users_branch FOREIGN KEY (branch_id) REFERENCES branches(id) NOT VALID;
ALTER TABLE users VALIDATE CONSTRAINT fk_users_branch;

DO $$
DECLARE
    table_name TEXT;
    tenant_tables TEXT[] := ARRAY[
        'categories', 'products', 'warehouses', 'warehouse_stock', 'stock_movements',
        'customers', 'suppliers', 'purchase_orders', 'purchase_order_items',
        'sale_orders', 'sale_order_items', 'return_orders', 'return_order_items',
        'payments', 'expenses', 'audit_logs', 'ai_model_versions', 'ai_query_log',
        'chat_conversations', 'chat_messages', 'chat_customer_sessions',
        'chat_support_tickets', 'tax_rules', 'tax_receipts', 'payroll_profiles',
        'payroll_periods', 'payroll_items', 'accounts', 'journal_entries', 'journal_lines'
    ];
BEGIN
    FOREACH table_name IN ARRAY tenant_tables LOOP
        EXECUTE format('ALTER TABLE %I ADD CONSTRAINT %I FOREIGN KEY (tenant_id) REFERENCES organizations(tenant_id) NOT VALID',
                       table_name, 'fk_' || table_name || '_organization_tenant');
        EXECUTE format('ALTER TABLE %I VALIDATE CONSTRAINT %I', table_name,
                       'fk_' || table_name || '_organization_tenant');
    END LOOP;
END $$;
