-- HR records are attached to existing staff accounts. Salary data remains in
-- payroll_profiles, which already carries payroll-specific access controls.
CREATE UNIQUE INDEX IF NOT EXISTS uq_users_tenant_id ON users (tenant_id, id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_products_tenant_id ON products (tenant_id, id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_warehouses_tenant_id ON warehouses (tenant_id, id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_customers_tenant_id ON customers (tenant_id, id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_sale_orders_tenant_id ON sale_orders (tenant_id, id);

CREATE TABLE hr_attendance_records (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    user_id BIGINT NOT NULL,
    work_date DATE NOT NULL,
    check_in TIME,
    check_out TIME,
    status VARCHAR(20) NOT NULL DEFAULT 'PRESENT',
    notes VARCHAR(500),
    created_by_id BIGINT REFERENCES users(id),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP,
    CONSTRAINT uk_hr_attendance_employee_date UNIQUE (tenant_id, user_id, work_date),
    CONSTRAINT ck_hr_attendance_status CHECK (status IN ('PRESENT', 'ABSENT', 'REMOTE', 'HOLIDAY')),
    CONSTRAINT ck_hr_attendance_times CHECK (check_in IS NULL OR check_out IS NULL OR check_out >= check_in),
    CONSTRAINT fk_hr_attendance_user_tenant FOREIGN KEY (tenant_id, user_id) REFERENCES users(tenant_id, id),
    CONSTRAINT fk_hr_attendance_branch_tenant FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);
CREATE INDEX idx_hr_attendance_branch_date ON hr_attendance_records (tenant_id, branch_id, work_date DESC);

CREATE TABLE hr_leave_requests (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    user_id BIGINT NOT NULL,
    leave_type VARCHAR(30) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    reason VARCHAR(1000),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    reviewed_by_id BIGINT REFERENCES users(id),
    reviewed_at TIMESTAMP,
    review_note VARCHAR(500),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_hr_leave_dates CHECK (end_date >= start_date),
    CONSTRAINT ck_hr_leave_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT fk_hr_leave_user_tenant FOREIGN KEY (tenant_id, user_id) REFERENCES users(tenant_id, id),
    CONSTRAINT fk_hr_leave_branch_tenant FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);
CREATE INDEX idx_hr_leave_branch_status ON hr_leave_requests (tenant_id, branch_id, status, start_date);

CREATE TABLE hr_employment_contracts (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    user_id BIGINT NOT NULL,
    contract_number VARCHAR(80) NOT NULL,
    contract_type VARCHAR(30) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    notes VARCHAR(1000),
    created_by_id BIGINT REFERENCES users(id),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_hr_contract_tenant_number UNIQUE (tenant_id, contract_number),
    CONSTRAINT ck_hr_contract_dates CHECK (end_date IS NULL OR end_date >= start_date),
    CONSTRAINT ck_hr_contract_status CHECK (status IN ('ACTIVE', 'EXPIRED', 'TERMINATED')),
    CONSTRAINT fk_hr_contract_user_tenant FOREIGN KEY (tenant_id, user_id) REFERENCES users(tenant_id, id),
    CONSTRAINT fk_hr_contract_branch_tenant FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);
CREATE INDEX idx_hr_contract_employee_status ON hr_employment_contracts (tenant_id, user_id, status);

CREATE TABLE crm_leads (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    lead_number VARCHAR(80) NOT NULL,
    contact_name VARCHAR(200) NOT NULL,
    company_name VARCHAR(200),
    email VARCHAR(255),
    phone VARCHAR(80),
    source VARCHAR(60),
    status VARCHAR(24) NOT NULL DEFAULT 'NEW',
    expected_value NUMERIC(15, 2) NOT NULL DEFAULT 0,
    assigned_to_id BIGINT,
    customer_id BIGINT,
    notes VARCHAR(2000),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP,
    CONSTRAINT uk_crm_lead_tenant_number UNIQUE (tenant_id, lead_number),
    CONSTRAINT uk_crm_lead_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT ck_crm_lead_status CHECK (status IN ('NEW', 'QUALIFIED', 'DISQUALIFIED', 'CONVERTED')),
    CONSTRAINT ck_crm_lead_value CHECK (expected_value >= 0),
    CONSTRAINT fk_crm_lead_assignee_tenant FOREIGN KEY (tenant_id, assigned_to_id) REFERENCES users(tenant_id, id),
    CONSTRAINT fk_crm_lead_customer_tenant FOREIGN KEY (tenant_id, customer_id) REFERENCES customers(tenant_id, id),
    CONSTRAINT fk_crm_lead_branch_tenant FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);
CREATE INDEX idx_crm_lead_pipeline ON crm_leads (tenant_id, branch_id, status, created_at DESC);

CREATE TABLE crm_opportunities (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    opportunity_number VARCHAR(80) NOT NULL,
    title VARCHAR(255) NOT NULL,
    lead_id BIGINT,
    customer_id BIGINT,
    owner_id BIGINT,
    stage VARCHAR(24) NOT NULL DEFAULT 'QUALIFICATION',
    amount NUMERIC(15, 2) NOT NULL DEFAULT 0,
    probability NUMERIC(5, 2) NOT NULL DEFAULT 0,
    commission_rate NUMERIC(5, 2) NOT NULL DEFAULT 0,
    expected_close_date DATE,
    notes VARCHAR(2000),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP,
    CONSTRAINT uk_crm_opportunity_tenant_number UNIQUE (tenant_id, opportunity_number),
    CONSTRAINT uk_crm_opportunity_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT ck_crm_opportunity_stage CHECK (stage IN ('QUALIFICATION', 'PROPOSAL', 'NEGOTIATION', 'WON', 'LOST')),
    CONSTRAINT ck_crm_opportunity_amount CHECK (amount >= 0),
    CONSTRAINT ck_crm_opportunity_probability CHECK (probability BETWEEN 0 AND 100),
    CONSTRAINT ck_crm_opportunity_commission CHECK (commission_rate BETWEEN 0 AND 100),
    CONSTRAINT fk_crm_opportunity_lead_tenant FOREIGN KEY (tenant_id, lead_id) REFERENCES crm_leads(tenant_id, id),
    CONSTRAINT fk_crm_opportunity_customer_tenant FOREIGN KEY (tenant_id, customer_id) REFERENCES customers(tenant_id, id),
    CONSTRAINT fk_crm_opportunity_owner_tenant FOREIGN KEY (tenant_id, owner_id) REFERENCES users(tenant_id, id),
    CONSTRAINT fk_crm_opportunity_branch_tenant FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);
CREATE INDEX idx_crm_opportunity_pipeline ON crm_opportunities (tenant_id, branch_id, stage, expected_close_date);

CREATE TABLE crm_quotations (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    quote_number VARCHAR(80) NOT NULL,
    opportunity_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
    valid_until DATE,
    subtotal NUMERIC(15, 2) NOT NULL DEFAULT 0,
    discount NUMERIC(15, 2) NOT NULL DEFAULT 0,
    tax NUMERIC(15, 2) NOT NULL DEFAULT 0,
    total NUMERIC(15, 2) NOT NULL DEFAULT 0,
    sale_order_id BIGINT,
    created_by_id BIGINT REFERENCES users(id),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_crm_quote_tenant_number UNIQUE (tenant_id, quote_number),
    CONSTRAINT uk_crm_quote_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uk_crm_quote_sale UNIQUE (tenant_id, sale_order_id),
    CONSTRAINT ck_crm_quote_status CHECK (status IN ('DRAFT', 'SENT', 'ACCEPTED', 'REJECTED', 'EXPIRED', 'CONVERTED')),
    CONSTRAINT ck_crm_quote_amounts CHECK (subtotal >= 0 AND discount >= 0 AND tax >= 0 AND total >= 0),
    CONSTRAINT fk_crm_quote_opportunity_tenant FOREIGN KEY (tenant_id, opportunity_id) REFERENCES crm_opportunities(tenant_id, id),
    CONSTRAINT fk_crm_quote_customer_tenant FOREIGN KEY (tenant_id, customer_id) REFERENCES customers(tenant_id, id),
    CONSTRAINT fk_crm_quote_sale_tenant FOREIGN KEY (tenant_id, sale_order_id) REFERENCES sale_orders(tenant_id, id),
    CONSTRAINT fk_crm_quote_branch_tenant FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);
CREATE INDEX idx_crm_quote_customer_status ON crm_quotations (tenant_id, customer_id, status);

CREATE TABLE crm_quotation_items (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    quotation_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    unit_price NUMERIC(15, 2) NOT NULL CHECK (unit_price > 0),
    line_total NUMERIC(15, 2) NOT NULL CHECK (line_total >= 0),
    CONSTRAINT fk_crm_quote_item_quote_tenant FOREIGN KEY (tenant_id, quotation_id) REFERENCES crm_quotations(tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_crm_quote_item_product_tenant FOREIGN KEY (tenant_id, product_id) REFERENCES products(tenant_id, id)
);

CREATE TABLE crm_commissions (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    opportunity_id BIGINT NOT NULL,
    sale_order_id BIGINT NOT NULL,
    owner_id BIGINT NOT NULL,
    rate NUMERIC(5, 2) NOT NULL CHECK (rate BETWEEN 0 AND 100),
    sale_amount NUMERIC(15, 2) NOT NULL CHECK (sale_amount >= 0),
    commission_amount NUMERIC(15, 2) NOT NULL CHECK (commission_amount >= 0),
    status VARCHAR(20) NOT NULL DEFAULT 'EARNED',
    payout_reference VARCHAR(120),
    paid_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_crm_commission_sale UNIQUE (tenant_id, sale_order_id),
    CONSTRAINT ck_crm_commission_status CHECK (status IN ('EARNED', 'PAID', 'VOID')),
    CONSTRAINT fk_crm_commission_opportunity_tenant FOREIGN KEY (tenant_id, opportunity_id) REFERENCES crm_opportunities(tenant_id, id),
    CONSTRAINT fk_crm_commission_sale_tenant FOREIGN KEY (tenant_id, sale_order_id) REFERENCES sale_orders(tenant_id, id),
    CONSTRAINT fk_crm_commission_owner_tenant FOREIGN KEY (tenant_id, owner_id) REFERENCES users(tenant_id, id),
    CONSTRAINT fk_crm_commission_branch_tenant FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);
CREATE INDEX idx_crm_commission_owner_status ON crm_commissions (tenant_id, owner_id, status);

CREATE TABLE manufacturing_boms (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    product_id BIGINT NOT NULL,
    version INTEGER NOT NULL DEFAULT 1,
    name VARCHAR(200) NOT NULL,
    batch_size INTEGER NOT NULL DEFAULT 1 CHECK (batch_size > 0),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by_id BIGINT REFERENCES users(id),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_manufacturing_bom_version UNIQUE (tenant_id, product_id, version),
    CONSTRAINT uk_manufacturing_bom_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT ck_manufacturing_bom_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT fk_manufacturing_bom_product_tenant FOREIGN KEY (tenant_id, product_id) REFERENCES products(tenant_id, id),
    CONSTRAINT fk_manufacturing_bom_branch_tenant FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);

CREATE TABLE manufacturing_bom_items (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    bom_id BIGINT NOT NULL,
    component_product_id BIGINT NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    notes VARCHAR(500),
    CONSTRAINT uk_manufacturing_bom_component UNIQUE (tenant_id, bom_id, component_product_id),
    CONSTRAINT fk_manufacturing_bom_item_bom_tenant FOREIGN KEY (tenant_id, bom_id) REFERENCES manufacturing_boms(tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_manufacturing_bom_item_product_tenant FOREIGN KEY (tenant_id, component_product_id) REFERENCES products(tenant_id, id)
);

CREATE TABLE production_orders (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    order_number VARCHAR(80) NOT NULL,
    bom_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    warehouse_id BIGINT NOT NULL,
    target_quantity INTEGER NOT NULL CHECK (target_quantity > 0),
    completed_quantity INTEGER NOT NULL DEFAULT 0 CHECK (completed_quantity >= 0),
    status VARCHAR(20) NOT NULL DEFAULT 'PLANNED',
    version INTEGER NOT NULL DEFAULT 0,
    expected_date DATE,
    total_material_cost NUMERIC(15, 2) NOT NULL DEFAULT 0,
    idempotency_key VARCHAR(100) NOT NULL,
    created_by_id BIGINT REFERENCES users(id),
    completed_by_id BIGINT REFERENCES users(id),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMP,
    CONSTRAINT uk_production_order_tenant_number UNIQUE (tenant_id, order_number),
    CONSTRAINT uk_production_order_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uk_production_order_idempotency UNIQUE (tenant_id, idempotency_key),
    CONSTRAINT ck_production_order_status CHECK (status IN ('PLANNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT fk_production_order_bom_tenant FOREIGN KEY (tenant_id, bom_id) REFERENCES manufacturing_boms(tenant_id, id),
    CONSTRAINT fk_production_order_product_tenant FOREIGN KEY (tenant_id, product_id) REFERENCES products(tenant_id, id),
    CONSTRAINT fk_production_order_warehouse_tenant FOREIGN KEY (tenant_id, warehouse_id) REFERENCES warehouses(tenant_id, id),
    CONSTRAINT fk_production_order_branch_tenant FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);
CREATE INDEX idx_production_orders_branch_status ON production_orders (tenant_id, branch_id, status, created_at DESC);

CREATE TABLE production_order_materials (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    production_order_id BIGINT NOT NULL,
    component_product_id BIGINT NOT NULL,
    required_quantity INTEGER NOT NULL CHECK (required_quantity > 0),
    unit_cost NUMERIC(15, 4) NOT NULL DEFAULT 0,
    CONSTRAINT uk_production_order_material UNIQUE (tenant_id, production_order_id, component_product_id),
    CONSTRAINT fk_production_material_order_tenant FOREIGN KEY (tenant_id, production_order_id) REFERENCES production_orders(tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_production_material_product_tenant FOREIGN KEY (tenant_id, component_product_id) REFERENCES products(tenant_id, id)
);
