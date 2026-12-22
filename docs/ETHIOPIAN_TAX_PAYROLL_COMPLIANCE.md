# Ethiopian Tax and Payroll Compliance Report

**Report Date:** 2026-12-22
**Jurisdiction:** Federal Democratic Republic of Ethiopia (Currency: ETB)
**Overall Legal Compliance Status:** **PENDING ACCOUNTANT & LEGAL VERIFICATION**

> **Important:** StockFlow does **not** claim "Fully Ethiopian Tax Compliant" status. Every seeded tax rule defaults to `ACCOUNTANT_REVIEW_REQUIRED`, and `PayrollService` blocks period finalization until authorized finance staff verify the applicable rules.

---

## 1. Implementation & Verification Matrix

| Module | Implemented | Technically Tested | Legally Verified | Pending Review |
| --- | :---: | :---: | :---: | --- |
| Employment Income Tax (Progressive, effective-dated) | Yes (`PayrollService`, `TaxRule`) | Yes (`PayrollCalculationUnitTest`: 6/6 pass) | **No** | Verify brackets & Proclamation No. 1395/2025 effective dates with accountant |
| Pension Contributions (Employee & Employer) | Yes (configurable rules) | Yes (`PayrollCalculationUnitTest`: 6/6 pass) | **No** | Confirm eligibility & rates under Proclamation No. 1268/2022 |
| VAT (Standard, Zero-rated, Exempt, Inclusive/Exclusive) | Yes (`TaxService`) | Yes (`TaxCalculationUnitTest`: 4/4 pass) | **No** | Confirm product/supply classifications under Proc. No. 1341/2024 |
| VAT Returns & Reversals | Yes (`TaxService.summary`) | Yes (`FinancialCalculationsTest`: 45/45 pass) | **No** | Input VAT from generic POs marked unverified/non-recoverable until evidenced |
| Withholding Tax | Configurable (no automatic unverified seeding) | N/A | **No** | Confirm applicability, supplier classification, thresholds, and directives |
| Tax Rule Audit Trail | **Fixed 2026-12-22** (`saveRule` + `verifyRule` log real actor) | Compiled | N/A | Complete maker-checker enforcement on rule verification recommended |
| Accounting Integration (`BigDecimal`) | Yes | Yes (`FinancialCalculationsTest`: 45/45 pass) | **No** | Accountant reconciliation sign-off required before filing |
| Compliance Findings Engine | Yes (`ComplianceService`) | Yes (`ComplianceServiceUnitTest`: 3/3 pass) | **No** | Statutory rules cited for guidance only |

---

## 2. Key Technical Safeguards
- All monetary calculations use `BigDecimal` with `RoundingMode.HALF_UP` (no floating-point arithmetic).
- Payroll periods snapshot rule versions and calculated amounts per employee; finalized periods cannot be finalized twice.
- Tax rules are effective-dated (`effectiveFrom`, `effectiveTo`) so historical payrolls remain reproducible.
- `TaxService.saveRule()` preserves existing `verificationStatus` on update so clients cannot self-certify rules.
- `TaxService.saveRule()` and `TaxService.verifyRule()` both record the authenticated user in `audit_logs`.
- Receipts uploaded through `TaxService` use `ObjectStorageService` with tenant-scoped namespaces and extension + content-type validation (`pdf`, `png`, `jpg`, `jpeg`, `webp`).

---

## 3. Required External Sign-Off Before Production Tax Filing
1. Engage an Ethiopian FTA/ERCA-licensed tax accountant to validate all tax rates, brackets, exemptions, and effective dates.
2. Verify each active rule in Tax Management (`VERIFIED` status) after reviewing official gazette/proclamation references.
3. Confirm supplier/product tax classifications and withholding applicability before treating summaries as return-ready.
4. Keep the UI label as **estimate / pending accountant review** until formal sign-off is documented.
