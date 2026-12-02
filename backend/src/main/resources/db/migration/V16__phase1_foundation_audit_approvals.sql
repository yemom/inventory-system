-- =============================================================================
-- StockFlow - V16: Phase 1 Foundation (Branch links, Audit trail, Approval engine)
-- Additive and forward-only; safe for clean and populated schemas.
-- =============================================================================

-- 1. Organization-level maker-checker enforcement flag
ALTER TABLE organizations
    ADD COLUMN IF NOT EXISTS strict_maker_checker BOOLEAN NOT NULL DEFAULT FALSE;

-- 2. Add branch_id across operational, financial, and audit tables
ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS branch_id VARCHAR(120);
ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS review_note VARCHAR(500);
ALTER TABLE return_orders ADD COLUMN IF NOT EXISTS branch_id VARCHAR(120);
ALTER TABLE payments ADD COLUMN IF NOT EXISTS branch_id VARCHAR(120);
ALTER TABLE expenses ADD COLUMN IF NOT EXISTS branch_id VARCHAR(120);
ALTER TABLE stock_movements ADD COLUMN IF NOT EXISTS branch_id VARCHAR(120);
ALTER TABLE journal_entries ADD COLUMN IF NOT EXISTS branch_id VARCHAR(120);

ALTER TABLE audit_logs ADD COLUMN IF NOT EXISTS branch_id VARCHAR(120);
ALTER TABLE audit_logs ADD COLUMN IF NOT EXISTS correlation_id VARCHAR(64);
ALTER TABLE audit_logs ADD COLUMN IF NOT EXISTS outcome VARCHAR(24);

-- 3. Safe backfills from linked authoritative entities (same tenant_id only)
UPDATE purchase_orders po
SET branch_id = w.branch_id
FROM warehouses w
WHERE po.branch_id IS NULL
  AND po.warehouse_id = w.id
  AND w.tenant_id = po.tenant_id
  AND w.branch_id IS NOT NULL;

UPDATE return_orders ro
SET branch_id = w.branch_id
FROM warehouses w
WHERE ro.branch_id IS NULL
  AND ro.warehouse_id = w.id
  AND w.tenant_id = ro.tenant_id
  AND w.branch_id IS NOT NULL;

UPDATE payments p
SET branch_id = so.branch_id
FROM sale_orders so
WHERE p.branch_id IS NULL
  AND p.sale_order_id = so.id
  AND so.tenant_id = p.tenant_id
  AND so.branch_id IS NOT NULL;

UPDATE payments p
SET branch_id = po.branch_id
FROM purchase_orders po
WHERE p.branch_id IS NULL
  AND p.purchase_order_id = po.id
  AND po.tenant_id = p.tenant_id
  AND po.branch_id IS NOT NULL;

UPDATE expenses e
SET branch_id = u.branch_id
FROM users u
WHERE e.branch_id IS NULL
  AND e.created_by_id = u.id
  AND u.tenant_id = e.tenant_id
  AND u.branch_id IS NOT NULL;

UPDATE stock_movements sm
SET branch_id = w.branch_id
FROM warehouses w
WHERE sm.branch_id IS NULL
  AND sm.warehouse_id = w.id
  AND w.tenant_id = sm.tenant_id
  AND w.branch_id IS NOT NULL;

-- 4. Composite tenant+branch foreign keys and indexes
DO $$
DECLARE
    tbl TEXT;
    branch_tables TEXT[] := ARRAY[
        'purchase_orders', 'return_orders', 'payments',
        'expenses', 'stock_movements', 'journal_entries', 'audit_logs'
    ];
    cname TEXT;
BEGIN
    FOREACH tbl IN ARRAY branch_tables LOOP
        cname := 'fk_' || tbl || '_tenant_branch';
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = cname) THEN
            EXECUTE format(
                'ALTER TABLE %I ADD CONSTRAINT %I FOREIGN KEY (tenant_id, branch_id) REFERENCES branches (tenant_id, id) NOT VALID',
                tbl, cname
            );
            EXECUTE format('ALTER TABLE %I VALIDATE CONSTRAINT %I', tbl, cname);
        END IF;
        EXECUTE format('CREATE INDEX IF NOT EXISTS %I ON %I (tenant_id, branch_id)', 'idx_' || tbl || '_tenant_branch', tbl);
    END LOOP;
END $$;

CREATE INDEX IF NOT EXISTS idx_audit_logs_tenant_ts ON audit_logs (tenant_id, timestamp DESC);
CREATE INDEX IF NOT EXISTS idx_audit_logs_tenant_entity ON audit_logs (tenant_id, entity_type, entity_id);
CREATE INDEX IF NOT EXISTS idx_audit_logs_correlation ON audit_logs (correlation_id);

-- 5. Unified approval policies, requests, and immutable history
CREATE TABLE IF NOT EXISTS approval_policies (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    entity_type VARCHAR(60) NOT NULL,
    required_permission VARCHAR(80) NOT NULL,
    threshold_amount NUMERIC(15, 2) NOT NULL DEFAULT 0,
    required_levels INTEGER NOT NULL DEFAULT 1,
    maker_checker_enforced BOOLEAN NOT NULL DEFAULT TRUE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP,
    CONSTRAINT uk_approval_policy_tenant_entity UNIQUE (tenant_id, entity_type)
);

CREATE TABLE IF NOT EXISTS approval_requests (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    entity_type VARCHAR(60) NOT NULL,
    entity_id VARCHAR(100) NOT NULL,
    reference VARCHAR(120),
    amount NUMERIC(15, 2),
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    current_level INTEGER NOT NULL DEFAULT 1,
    required_levels INTEGER NOT NULL DEFAULT 1,
    requested_by_id BIGINT REFERENCES users(id),
    requested_by_username VARCHAR(120),
    requested_at TIMESTAMP NOT NULL DEFAULT NOW(),
    resolved_by_id BIGINT REFERENCES users(id),
    resolved_by_username VARCHAR(120),
    resolved_at TIMESTAMP,
    delegated_to_id BIGINT REFERENCES users(id),
    escalated BOOLEAN NOT NULL DEFAULT FALSE,
    escalation_reason VARCHAR(500),
    notes VARCHAR(1000),
    version INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT uk_approval_req_tenant_entity UNIQUE (tenant_id, entity_type, entity_id),
    CONSTRAINT fk_approval_req_tenant_branch FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);

CREATE INDEX IF NOT EXISTS idx_approval_req_tenant_status ON approval_requests (tenant_id, status, requested_at DESC);
CREATE INDEX IF NOT EXISTS idx_approval_req_tenant_branch ON approval_requests (tenant_id, branch_id);

CREATE TABLE IF NOT EXISTS approval_history (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    approval_request_id BIGINT NOT NULL REFERENCES approval_requests(id) ON DELETE CASCADE,
    level INTEGER NOT NULL DEFAULT 1,
    action VARCHAR(32) NOT NULL,
    actor_id BIGINT REFERENCES users(id),
    actor_username VARCHAR(120),
    note VARCHAR(1000),
    correlation_id VARCHAR(64),
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_approval_hist_request ON approval_history (approval_request_id, created_at ASC);

-- 6. Hibernate validation alignment on ai_query_log
ALTER TABLE ai_query_log ALTER COLUMN question TYPE TEXT;
ALTER TABLE ai_query_log ADD COLUMN IF NOT EXISTS resolved_parameters TEXT;
ALTER TABLE ai_query_log ADD COLUMN IF NOT EXISTS result_payload TEXT;
ALTER TABLE ai_query_log ADD COLUMN IF NOT EXISTS model_versions VARCHAR(255);
ALTER TABLE ai_query_log ADD COLUMN IF NOT EXISTS outcome VARCHAR(30);
ALTER TABLE ai_query_log ADD COLUMN IF NOT EXISTS duration_ms BIGINT;
