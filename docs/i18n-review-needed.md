# Amharic (አማርኛ) Translations Needing Native-Speaker Review

These 30 keys are the highest-priority items for a native Amharic speaker (ideally familiar with Ethiopian retail, accounting, and tax terminology) to proofread.

| # | Key | English | Current Amharic | Why Review |
|---|---|---|---|---|
| 1 | `settings.organizationSecurityAmpMakerChecker` | Organization Security & Maker-Checker | የድርጅት ደህንነት እና አዘጋጅ-አረጋጋጭ | Financial control term ("maker-checker") |
| 2 | `settings.strictMakerCheckerEnforcement` | Strict Maker-Checker Enforcement | ጥብቅ የአዘጋጅ-አረጋጋጭ አፈጻጸም | Financial control term |
| 3 | `accounting.accrualBasisStatementOfComprehensive` | Accrual basis statement of comprehensive income | በተከማቸ መሰረት የተዘጋጀ አጠቃላይ የገቢ እና ትርፋማነት መግለጫ | Accounting term ("accrual basis") |
| 4 | `accounting.trialBalanceEquilibrium` | Trial Balance Equilibrium | የሙከራ ቀሪ ሂሳብ ሚዛን | Double-entry accounting phrasing |
| 5 | `accounting.invariantBalanced` | Invariant Balanced | ሚዛናዊ ነው | Short badge label for balanced journal entry |
| 6 | `accounting.reversePostedEntry` | Reverse Posted Entry | የተመዘገበ ግቤት ገልብጥ | "Reverse" in accounting context |
| 7 | `accounting.subledgerReconciliation` | Subledger Reconciliation | የንዑስ መዝገብ ማስታረቅ | Technical accounting phrase |
| 8 | `accounting.ownerAposSEquity` | Owner's Equity | የባለቤት ካፒታል | Prefer ፍትሃዊ ድርሻ / የባለቤት ካፒታል? |
| 9 | `accounting.hamle30August6Sene` | Hamle 30 (August 6) / Sene 30 | ሐምሌ 30 / ሰኔ 30 | Verify Ethiopian fiscal calendar wording |
| 10 | `accounting.proclamationNo2852002Reconcile` | Proclamation No. 285/2002... | አዋጅ ቁጥር 285/2002። ... | Check latest VAT proclamation number |
| 11 | `payroll.scheduleAProgressiveTax` | Schedule A progressive tax | የሰንጠረዥ ሀ ተራማጅ ግብር | Ethiopian tax law terminology |
| 12 | `payroll.ethiopianPayrollComplianceNote` | Employment income tax uses Proclamation No. 1395/2025... | ...አዋጅ ቁጥር 1395/2025... | Confirm proclamation wording & dates |
| 13 | `payroll.allFiguresFromFinalizedPayroll` | Proclamation No. 979/2016 / 715/2011 | ...አዋጅ ቁጥር 979/2016 / 715/2011 | Align with 1395/2025 & 1268/2022 if updated |
| 14 | `tax.withholdingTaxDeducted` | Withholding Tax (Deducted) | የተቀነሰ ግብር (Withholding) | Check preferred Amharic term (ተቀናሽ ግብር) |
| 15 | `tax.zeroRatedSupplies` | Zero-Rated Supplies | ዜሮ መጠን ያላቸው አቅርቦቶች | Tax terminology |
| 16 | `tax.recoverableInputVat` | Recoverable Input VAT | ተመላሽ የግብዓት VAT | Check ተመላሽ vs ተቀናሽ |
| 17 | `tax.ethiopianStatutoryTaxLiabilityBreakdown` | Proclamation No. 1341/2024 & 979/2016 | ...አዋጅ ቁጥር 1341/2024 እና 979/2016 | Statutory wording check |
| 18 | `manufacturing.versionedDiscreteBillsOfMaterial` | Versioned discrete bills of material... | ስሪት ያላቸው የእቃ ማውጫዎች (BOM)... | Manufacturing term ("BOM") |
| 19 | `inventory.movingWeightedAverage` | moving weighted average | ተንቀሳቃሽ አማካይ ዋጋ | Inventory costing method |
| 20 | `inventory.unrealisedMargin` | Unrealised Margin | ያልተገኘ ትርፍ ህዳግ | Accounting/inventory margin phrasing |
| 21 | `inventory.stockLossShrinkage` | Stock Loss & Shrinkage | የስቶክ ኪሳራ እና መቀነስ | Retail term ("shrinkage") |
| 22 | `dashboard.deterministicHoltWinters` | Deterministic Holt-Winters / Daily Pattern | Holt-Winters / እለታዊ ንድፍ | Statistical forecasting term |
| 23 | `dashboard.deterministicNote` | (deterministic — no AI provider configured) | (የተወሰነ — ምንም የAI አቅራቢ አልተዋቀረም) | Technical tone in Amharic |
| 24 | `dashboard.workingCapitalStanding` | Working Capital Standing | የስራ ካፒታል አቋም | Financial phrasing |
| 25 | `dashboard.netCreditSurplus` | net credit surplus | የተጣራ ክሬዲት ትርፍ | Financial phrasing |
| 26 | `intelligence.accuracyIsMeasuredByBacktesting` | Accuracy is measured by backtesting... | ትክክለኛነት የሚለካው... | ML term ("backtesting") |
| 27 | `POS.chapaHostedCheckout` | Chapa hosted checkout · | የChapa የመስመር ላይ ክፍያ · | Payment gateway label |
| 28 | `POS.resolveCheckoutSafely` | Resolve checkout safely | ክፍያውን በደህና ፍታ | Button wording length & clarity |
| 29 | `finance.reconciliationRequired` | RECONCILIATION REQUIRED | ማስታረቅ ያስፈልጋል | Badge length check on mobile |
| 30 | `common.history` | History ( | ታሪክ ( | Fragmented UI string (candidate to convert to `{{count}}` in future refactor) |

## Future Improvements Noted
- Some legacy JSX strings had split fragments like `"History ("`, `"Pending Queue ("`, `"Compliance Findings & Audit Trail ("` where a count badge follows inline. Converting them to full ICU/interpolated sentences (e.g. `"History ({{count}})"`) will improve Amharic word order flexibility.
- Ethiopian Calendar (EC) display toggle is not yet implemented; dates currently use `am-ET-u-ca-gregory` via `Intl.DateTimeFormat`.
- `backend/src/main/java/com/inventory/backend/exception` and service classes still return English message text alongside stable error codes. Frontend should translate by error code (`errors.<code>`) first when available.
