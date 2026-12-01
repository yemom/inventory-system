-- A branch reference must always belong to the same organization as its row.
-- Nullable branch IDs remain valid for legacy records whose free-text branch
-- name could not be mapped without guessing.
ALTER TABLE branches
    ADD CONSTRAINT uk_branches_tenant_id UNIQUE (tenant_id, id);

ALTER TABLE warehouses DROP CONSTRAINT IF EXISTS fk_warehouses_branch;
ALTER TABLE warehouses
    ADD CONSTRAINT fk_warehouses_tenant_branch
    FOREIGN KEY (tenant_id, branch_id) REFERENCES branches (tenant_id, id) NOT VALID;
ALTER TABLE warehouses VALIDATE CONSTRAINT fk_warehouses_tenant_branch;

ALTER TABLE users DROP CONSTRAINT IF EXISTS fk_users_branch;
ALTER TABLE users
    ADD CONSTRAINT fk_users_tenant_branch
    FOREIGN KEY (tenant_id, branch_id) REFERENCES branches (tenant_id, id) NOT VALID;
ALTER TABLE users VALIDATE CONSTRAINT fk_users_tenant_branch;

CREATE INDEX IF NOT EXISTS idx_warehouses_tenant_branch ON warehouses (tenant_id, branch_id);
CREATE INDEX IF NOT EXISTS idx_users_tenant_branch ON users (tenant_id, branch_id);
