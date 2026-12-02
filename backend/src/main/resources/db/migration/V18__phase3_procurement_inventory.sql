-- =============================================================================
-- StockFlow - V18: Phase 3 Complete Procurement & Inventory Lifecycle
-- Additive and forward-only; safe for clean and populated schemas.
-- =============================================================================

-- 1. Purchase Order extensions (landed cost, requisition link)
ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS landed_cost_total NUMERIC(15, 2) NOT NULL DEFAULT 0;
ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS requisition_id BIGINT;

-- 2. Purchase Requisitions
CREATE TABLE IF NOT EXISTS purchase_requisitions (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    warehouse_id BIGINT REFERENCES warehouses(id),
    requisition_number VARCHAR(80) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    needed_by DATE,
    total_estimated_cost NUMERIC(15, 2) NOT NULL DEFAULT 0,
    notes VARCHAR(1000),
    requested_by_id BIGINT REFERENCES users(id),
    approved_by_id BIGINT REFERENCES users(id),
    approved_at TIMESTAMP,
    review_note VARCHAR(500),
    purchase_order_id BIGINT REFERENCES purchase_orders(id),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP,
    CONSTRAINT uk_purchase_req_tenant_number UNIQUE (tenant_id, requisition_number),
    CONSTRAINT fk_purchase_req_tenant_branch FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);

CREATE TABLE IF NOT EXISTS purchase_requisition_items (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    requisition_id BIGINT NOT NULL REFERENCES purchase_requisitions(id) ON DELETE CASCADE,
    product_id BIGINT NOT NULL REFERENCES products(id),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    estimated_unit_cost NUMERIC(15, 2) NOT NULL DEFAULT 0,
    notes VARCHAR(500)
);

-- 3. RFQs & Supplier Quotations
CREATE TABLE IF NOT EXISTS rfqs (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    rfq_number VARCHAR(80) NOT NULL,
    requisition_id BIGINT REFERENCES purchase_requisitions(id),
    title VARCHAR(255) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    closing_date DATE,
    awarded_quotation_id BIGINT,
    purchase_order_id BIGINT REFERENCES purchase_orders(id),
    created_by_id BIGINT REFERENCES users(id),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_rfqs_tenant_number UNIQUE (tenant_id, rfq_number),
    CONSTRAINT fk_rfqs_tenant_branch FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);

CREATE TABLE IF NOT EXISTS supplier_quotations (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    rfq_id BIGINT NOT NULL REFERENCES rfqs(id) ON DELETE CASCADE,
    supplier_id BIGINT NOT NULL REFERENCES suppliers(id),
    quotation_number VARCHAR(80) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'SUBMITTED',
    total_amount NUMERIC(15, 2) NOT NULL DEFAULT 0,
    lead_time_days INTEGER NOT NULL DEFAULT 7,
    valid_until DATE,
    notes VARCHAR(1000),
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS supplier_quotation_items (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    quotation_id BIGINT NOT NULL REFERENCES supplier_quotations(id) ON DELETE CASCADE,
    product_id BIGINT NOT NULL REFERENCES products(id),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    unit_cost NUMERIC(15, 2) NOT NULL DEFAULT 0,
    line_total NUMERIC(15, 2) NOT NULL DEFAULT 0
);

-- 4. Supplier Invoices & 3-Way Matching
CREATE TABLE IF NOT EXISTS supplier_invoices (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    invoice_number VARCHAR(100) NOT NULL,
    purchase_order_id BIGINT NOT NULL REFERENCES purchase_orders(id),
    supplier_id BIGINT REFERENCES suppliers(id),
    invoice_date DATE NOT NULL,
    due_date DATE,
    subtotal NUMERIC(15, 2) NOT NULL,
    tax_amount NUMERIC(15, 2) NOT NULL DEFAULT 0,
    landed_cost_amount NUMERIC(15, 2) NOT NULL DEFAULT 0,
    total_amount NUMERIC(15, 2) NOT NULL,
    paid_amount NUMERIC(15, 2) NOT NULL DEFAULT 0,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING_MATCH',
    match_notes VARCHAR(1000),
    journal_entry_id BIGINT REFERENCES journal_entries(id),
    created_by_id BIGINT REFERENCES users(id),
    approved_by_id BIGINT REFERENCES users(id),
    approved_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_sup_inv_tenant_num UNIQUE (tenant_id, invoice_number),
    CONSTRAINT fk_sup_inv_tenant_branch FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);

-- 5. Warehouse Bins / Locations, Stock Lots / Expiry, Reservations, Cycle Counts
CREATE TABLE IF NOT EXISTS warehouse_locations (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    warehouse_id BIGINT NOT NULL REFERENCES warehouses(id),
    code VARCHAR(60) NOT NULL,
    name VARCHAR(150) NOT NULL,
    location_type VARCHAR(30) NOT NULL DEFAULT 'BIN',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_wh_loc_tenant_wh_code UNIQUE (tenant_id, warehouse_id, code)
);

CREATE TABLE IF NOT EXISTS stock_lots (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    product_id BIGINT NOT NULL REFERENCES products(id),
    warehouse_id BIGINT NOT NULL REFERENCES warehouses(id),
    location_id BIGINT REFERENCES warehouse_locations(id),
    lot_number VARCHAR(80) NOT NULL,
    serial_number VARCHAR(100),
    manufacture_date DATE,
    expiry_date DATE,
    quantity_on_hand INTEGER NOT NULL DEFAULT 0 CHECK (quantity_on_hand >= 0),
    quantity_reserved INTEGER NOT NULL DEFAULT 0 CHECK (quantity_reserved >= 0),
    unit_cost NUMERIC(15, 4) NOT NULL DEFAULT 0,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_stock_lots_tenant_prod_wh_lot UNIQUE (tenant_id, product_id, warehouse_id, lot_number)
);

CREATE INDEX IF NOT EXISTS idx_stock_lots_expiry ON stock_lots (tenant_id, expiry_date);

CREATE TABLE IF NOT EXISTS stock_reservations (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    product_id BIGINT NOT NULL REFERENCES products(id),
    warehouse_id BIGINT NOT NULL REFERENCES warehouses(id),
    lot_id BIGINT REFERENCES stock_lots(id),
    sale_order_id BIGINT REFERENCES sale_orders(id),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    reference VARCHAR(120),
    created_by_id BIGINT REFERENCES users(id),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_stock_res_tenant_branch FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);

CREATE TABLE IF NOT EXISTS cycle_counts (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    warehouse_id BIGINT NOT NULL REFERENCES warehouses(id),
    count_number VARCHAR(80) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    counted_by_id BIGINT REFERENCES users(id),
    approved_by_id BIGINT REFERENCES users(id),
    approved_at TIMESTAMP,
    notes VARCHAR(500),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_cycle_counts_tenant_num UNIQUE (tenant_id, count_number),
    CONSTRAINT fk_cycle_counts_tenant_branch FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);

CREATE TABLE IF NOT EXISTS cycle_count_lines (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    cycle_count_id BIGINT NOT NULL REFERENCES cycle_counts(id) ON DELETE CASCADE,
    product_id BIGINT NOT NULL REFERENCES products(id),
    location_id BIGINT REFERENCES warehouse_locations(id),
    expected_qty INTEGER NOT NULL,
    counted_qty INTEGER NOT NULL,
    variance_qty INTEGER NOT NULL,
    unit_cost NUMERIC(15, 4) NOT NULL DEFAULT 0,
    variance_value NUMERIC(15, 2) NOT NULL DEFAULT 0
);
