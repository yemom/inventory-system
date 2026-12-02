-- =============================================================================
-- StockFlow - V17: Phase 2 Finance & Accounting ERP (GL Periods, Banking, AR/AP, Credit Notes, Outbox)
-- Additive and forward-only; safe for clean and populated schemas.
-- =============================================================================

-- 1. Chart of Accounts extensions (hierarchy, normal balance, opening balance, control flag)
ALTER TABLE accounts ADD COLUMN IF NOT EXISTS parent_account_id BIGINT REFERENCES accounts(id);
ALTER TABLE accounts ADD COLUMN IF NOT EXISTS normal_balance VARCHAR(10);
ALTER TABLE accounts ADD COLUMN IF NOT EXISTS opening_balance NUMERIC(15, 2) NOT NULL DEFAULT 0;
ALTER TABLE accounts ADD COLUMN IF NOT EXISTS is_control_account BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE accounts
SET normal_balance = CASE
    WHEN UPPER(category) IN ('ASSET', 'EXPENSE') THEN 'DEBIT'
    ELSE 'CREDIT'
END
WHERE normal_balance IS NULL;

UPDATE accounts
SET is_control_account = TRUE
WHERE code IN ('1100', '1200', '2010')
  AND is_control_account = FALSE;

-- 2. Partial unique index preventing duplicate non-reversed source postings per tenant
CREATE UNIQUE INDEX IF NOT EXISTS uk_journal_entries_tenant_source
    ON journal_entries (tenant_id, source_type, source_id)
    WHERE source_id IS NOT NULL AND status <> 'REVERSED';

-- 3. Payment journal sync & bank account link
ALTER TABLE payments ADD COLUMN IF NOT EXISTS journal_synced BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE payments ADD COLUMN IF NOT EXISTS bank_account_id BIGINT;

-- 4. Accounting periods (open/closed control & closing entry trace)
CREATE TABLE IF NOT EXISTS accounting_periods (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    period_code VARCHAR(20) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    closed_at TIMESTAMP,
    closed_by_id BIGINT REFERENCES users(id),
    reopened_at TIMESTAMP,
    reopened_by_id BIGINT REFERENCES users(id),
    closing_journal_id BIGINT REFERENCES journal_entries(id),
    notes VARCHAR(500),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP,
    CONSTRAINT uk_accounting_periods_tenant_code UNIQUE (tenant_id, period_code)
);

CREATE INDEX IF NOT EXISTS idx_accounting_periods_tenant_status
    ON accounting_periods (tenant_id, status, period_code);

-- 5. Cash & Bank Management
CREATE TABLE IF NOT EXISTS bank_accounts (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    account_name VARCHAR(150) NOT NULL,
    account_number VARCHAR(80) NOT NULL,
    bank_name VARCHAR(120) NOT NULL,
    account_type VARCHAR(30) NOT NULL DEFAULT 'BANK',
    currency VARCHAR(10) NOT NULL DEFAULT 'ETB',
    gl_account_id BIGINT REFERENCES accounts(id),
    current_balance NUMERIC(15, 2) NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP,
    CONSTRAINT uk_bank_accounts_tenant_num UNIQUE (tenant_id, account_number),
    CONSTRAINT fk_bank_accounts_tenant_branch FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);

CREATE INDEX IF NOT EXISTS idx_bank_accounts_tenant_branch ON bank_accounts (tenant_id, branch_id);

CREATE TABLE IF NOT EXISTS bank_reconciliations (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    bank_account_id BIGINT NOT NULL REFERENCES bank_accounts(id),
    statement_date DATE NOT NULL,
    statement_ending_balance NUMERIC(15, 2) NOT NULL,
    book_balance NUMERIC(15, 2) NOT NULL,
    difference NUMERIC(15, 2) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    reconciled_by_id BIGINT REFERENCES users(id),
    reconciled_at TIMESTAMP,
    notes VARCHAR(500),
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS bank_transactions (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    bank_account_id BIGINT NOT NULL REFERENCES bank_accounts(id),
    transaction_date DATE NOT NULL,
    transaction_type VARCHAR(30) NOT NULL,
    amount NUMERIC(15, 2) NOT NULL,
    reference VARCHAR(120),
    description VARCHAR(500),
    counterparty_account_id BIGINT REFERENCES bank_accounts(id),
    journal_entry_id BIGINT REFERENCES journal_entries(id),
    reconciled BOOLEAN NOT NULL DEFAULT FALSE,
    reconciliation_id BIGINT REFERENCES bank_reconciliations(id),
    created_by_id BIGINT REFERENCES users(id),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_bank_tx_tenant_branch FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);

CREATE INDEX IF NOT EXISTS idx_bank_tx_account_date ON bank_transactions (tenant_id, bank_account_id, transaction_date DESC);

-- 6. Customer & Supplier Credit Notes
CREATE TABLE IF NOT EXISTS credit_notes (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    credit_note_number VARCHAR(80) NOT NULL,
    note_type VARCHAR(24) NOT NULL,
    customer_id BIGINT REFERENCES customers(id),
    supplier_id BIGINT REFERENCES suppliers(id),
    sale_order_id BIGINT REFERENCES sale_orders(id),
    purchase_order_id BIGINT REFERENCES purchase_orders(id),
    return_order_id BIGINT REFERENCES return_orders(id),
    amount NUMERIC(15, 2) NOT NULL,
    applied_amount NUMERIC(15, 2) NOT NULL DEFAULT 0,
    status VARCHAR(24) NOT NULL DEFAULT 'ISSUED',
    reason VARCHAR(500),
    journal_entry_id BIGINT REFERENCES journal_entries(id),
    created_by_id BIGINT REFERENCES users(id),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_credit_notes_tenant_number UNIQUE (tenant_id, credit_note_number),
    CONSTRAINT fk_credit_notes_tenant_branch FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id)
);

-- 7. Reliable Transactional Outbox for accounting event dispatch & retry
CREATE TABLE IF NOT EXISTS accounting_outbox_events (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(100) NOT NULL DEFAULT 'default' REFERENCES organizations(tenant_id),
    branch_id VARCHAR(120),
    event_type VARCHAR(60) NOT NULL,
    source_type VARCHAR(50) NOT NULL,
    source_id VARCHAR(100) NOT NULL,
    payload TEXT,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    retry_count INTEGER NOT NULL DEFAULT 0,
    last_error TEXT,
    processed_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_acc_outbox_tenant_source_event UNIQUE (tenant_id, source_type, source_id, event_type)
);

CREATE INDEX IF NOT EXISTS idx_acc_outbox_status ON accounting_outbox_events (status, created_at ASC);
