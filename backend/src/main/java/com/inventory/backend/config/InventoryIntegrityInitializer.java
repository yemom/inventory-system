package com.inventory.backend.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Installs database-level safeguards that Hibernate's {@code ddl-auto=update}
 * cannot add to an existing table. The constraint is NOT VALID so legacy rows
 * remain readable, while every new insert or update is protected immediately.
 */
@Slf4j
@Component
public class InventoryIntegrityInitializer {

    private final JdbcTemplate jdbcTemplate;

    public InventoryIntegrityInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void applyInventoryConstraints() {
        try {
            jdbcTemplate.execute("""
                    DO $$
                    BEGIN
                        IF NOT EXISTS (
                            SELECT 1 FROM pg_constraint
                            WHERE conname = 'chk_products_quantity_non_negative'
                        ) THEN
                            ALTER TABLE products
                                ADD CONSTRAINT chk_products_quantity_non_negative
                                CHECK (quantity >= 0) NOT VALID;
                        END IF;
                    END $$
                    """);
            log.info("Verified products quantity integrity constraint");

            jdbcTemplate.execute("""
                    DO $$
                    BEGIN
                        IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'products' AND column_name = 'version') THEN
                            UPDATE products SET version = 0 WHERE version IS NULL;
                            ALTER TABLE products ALTER COLUMN version SET DEFAULT 0;
                        END IF;
                        IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'purchase_orders' AND column_name = 'version') THEN
                            UPDATE purchase_orders SET version = 0 WHERE version IS NULL;
                            ALTER TABLE purchase_orders ALTER COLUMN version SET DEFAULT 0;
                        END IF;
                        IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'sale_orders' AND column_name = 'version') THEN
                            UPDATE sale_orders SET version = 0 WHERE version IS NULL;
                            ALTER TABLE sale_orders ALTER COLUMN version SET DEFAULT 0;
                        END IF;
                        IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'purchase_orders' AND column_name = 'landed_cost_total') THEN
                            UPDATE purchase_orders SET landed_cost_total = 0 WHERE landed_cost_total IS NULL;
                            ALTER TABLE purchase_orders ALTER COLUMN landed_cost_total SET DEFAULT 0;
                            ALTER TABLE purchase_orders ALTER COLUMN landed_cost_total SET NOT NULL;
                        END IF;
                    END $$
                    """);
        } catch (Exception exception) {
            log.warn("Could not apply products quantity integrity constraint: {}", exception.getMessage());
        }
    }
}
