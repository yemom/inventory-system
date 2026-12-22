# StockFlow Database Backup, Recovery, and File Storage Guide

**Last Updated:** 2026-12-22

---

## 1. File Storage Architecture

StockFlow defines a storage abstraction so business uploads (tax receipts, supplier docs, attachments) do not couple directly to local disk:

- **Interface:** `backend/src/main/java/com/inventory/backend/storage/ObjectStorageService.java`
- **Default dev/single-node adapter:** `LocalObjectStorageService.java` (root configurable via `app.storage.local.root`, defaulting to `${user.home}/stockflow-uploads`).
- **Tenant isolation:** Files are stored under `<tenantId>/receipts/<timestamp>_<sanitized_filename>` with normalized path-traversal protection (`startsWith(rootDir)`).
- **Validation:** Extension allowlist (`pdf`, `png`, `jpg`, `jpeg`, `webp`) and content-type allowlist enforced in `TaxService.saveReceipt()`.
- **Production recommendation:** Implement an S3-compatible adapter (AWS S3, MinIO, or Cloudflare R2) using private buckets, server-side encryption, and short-lived pre-signed download URLs.

---

## 2. Automated PostgreSQL Backup Strategy

Never commit database backups to Git (`*.tar`, `*.dump`, `*.sql.gz`, `*.bak` are ignored in `.gitignore`).

### Nightly Logical Backup (`pg_dump`)
```bash
#!/usr/bin/env bash
set -euo pipefail

BACKUP_DIR="/var/backups/stockflow"
mkdir -p "$BACKUP_DIR"
TIMESTAMP="$(date -u +%Y%m%d_%H%M%S)"
BACKUP_FILE="${BACKUP_DIR}/stockflow_${TIMESTAMP}.dump"

# Credentials supplied from environment/secret manager only
pg_dump \
  --format=custom \
  --compress=9 \
  --no-owner \
  --no-privileges \
  --file="$BACKUP_FILE" \
  "$DATABASE_URL"

# Verify archive readability
pg_restore --list "$BACKUP_FILE" > /dev/null

# Optional: encrypt with gpg/age and upload to private S3 bucket
# aws s3 cp "$BACKUP_FILE.gpg" "s3://${BACKUP_BUCKET}/postgres/"
```

### Recommended Retention Policy
- **Daily backups:** 14 days
- **Weekly backups:** 8 weeks
- **Monthly backups:** 12 months (7 years for statutory financial/tax archives where required)

### Suggested Targets (Adjust to Hosting Tier)
- **RPO (Recovery Point Objective):** 24 hours with nightly `pg_dump` (≤ 5 minutes if WAL/PITR enabled on managed PostgreSQL).
- **RTO (Recovery Time Objective):** 30–60 minutes to restore from a verified custom-format dump.

---

## 3. Restore Procedure (PowerShell / Bash)

1. Restore into a **staging/test** database first to verify integrity:
   ```powershell
   pg_restore --clean --if-exists --no-owner --no-privileges -d $env:RESTORE_DATABASE_URL .\stockflow_YYYYMMDD_HHMMSS.dump
   ```
2. Run row-count and Flyway schema checks:
   ```sql
   SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;
   SELECT COUNT(*) FROM users;
   SELECT COUNT(*) FROM sale_orders;
   SELECT COUNT(*) FROM journal_entries;
   ```
3. Start the backend and verify `/actuator/health` returns `UP`.

---

## 4. Flyway Migration Safety
- Migrations live in `backend/src/main/resources/db/migration/` (`V1`–`V23`).
- `spring.jpa.hibernate.ddl-auto=validate` ensures Hibernate never alters production schemas implicitly.
- Always take a verified backup **before** deploying new migrations.
- For irreversible migrations (column drops, data rewrites), use a **forward-recovery** migration rather than attempting destructive rollback.
