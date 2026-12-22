# StockFlow i18n Audit

Generated automatically during Phase 1.

## Summary

- **English dictionary keys**: 277
- **Amharic dictionary keys**: 276
- **Missing in Amharic**: 1 (errors.fallbackOnly)
- **Empty in Amharic**: 0
- **Identical to English**: 0
- **Mixed English/Amharic in Amharic values**: 0
- **Frontend hardcoded strings & formatting**: 2540 across 90 files
- **Backend hardcoded exception/validation messages**: 539

## A & B. Dictionary Discrepancies

- Missing in `am-ET.ts`: `errors.fallbackOnly`
- Extra in `am-ET.ts`: None
- Mixed English/Amharic in `am-ET.ts`: None

## C, D, F. Frontend Hardcoded Strings & Formatting

### frontend/src/app/(dashboard)/staff/page.tsx (99)
- L83 [prop:label]: `Manager`
- L84 [prop:label]: `Supervisor`
- L85 [prop:label]: `Cashier`
- L86 [prop:label]: `Inventory Staff`
- L87 [prop:label]: `Accountant`
- L88 [prop:label]: `Human Resources`
- L89 [prop:label]: `Manufacturing`
- L106 [prop:label]: `Name`
- L107 [prop:label]: `Date Joined`
- L108 [prop:label]: `Last Login`
- L109 [prop:label]: `Status`
- L134 [hardcoded-locale-format]: `new Date(value).toLocaleDateString`
- L135 [hardcoded-locale-format]: `new Date(value).toLocaleString`
- L340 [prop:title]: `Remove Staff Member`
- L342 [prop:label]: `Remove`
- L447 [jsx-text]: `Access denied. Staff Management requires staff view permission.`
- L453 [jsx-attr:title]: `Staff`
- L454 [jsx-attr:subtitle]: `Manage staff members, roles, access permissions, and account status.`
- L458 [jsx-text]: `Refresh`
- L462 [jsx-text]: `Add Staff Member`
- L470 [jsx-attr:title]: `Total Staff`
- L471 [jsx-attr:title]: `Active Staff`
- L472 [jsx-attr:title]: `Inactive Staff`
- L473 [jsx-attr:title]: `Managers`
- L474 [jsx-attr:title]: `Supervisors`
- L475 [jsx-attr:title]: `Cashiers`
- L476 [jsx-attr:title]: `Inventory Staff`
- L482 [jsx-attr:placeholder]: `Search name, ID, email, phone`
- L483 [jsx-attr:placeholder]: `All roles`
- L484 [jsx-attr:placeholder]: `All departments`
- L485 [jsx-attr:placeholder]: `All branches`
- L486 [jsx-attr:placeholder]: `All warehouses`
- L490 [jsx-text]: `All`
- L491 [jsx-text]: `Active`
- L492 [jsx-text]: `Inactive`
- L506 [jsx-text]: `Loading staff members...`
- L508 [jsx-text]: `No staff members found.`
- L525 [jsx-attr:title]: `View staff details`
- L526 [jsx-attr:title]: `Edit staff`
- L527 [jsx-attr:title]: `Activate or deactivate`
- L528 [jsx-attr:title]: `Reset password`
- L529 [jsx-attr:title]: `Remove staff`
- L539 [jsx-text]: `Page`
- L539 [jsx-text]: `of`
- L541 [jsx-text]: `Previous`
- L542 [jsx-text]: `Next`
- L551 [jsx-text]: `Personal Information`
- L553 [jsx-attr:label]: `First Name *`
- L554 [jsx-attr:label]: `Last Name *`
- L555 [jsx-attr:label]: `Gender`
- L555 [jsx-attr:placeholder]: `Select gender`
- L555 [prop:label]: `Female`
- L555 [prop:label]: `Male`
- L556 [jsx-attr:label]: `Date of Birth`
- L557 [jsx-attr:label]: `Phone Number *`
- L558 [jsx-attr:label]: `Email *`
- L559 [jsx-attr:label]: `Profile Photo URL`
- L560 [jsx-attr:label]: `Address`
- L565 [jsx-text]: `Employment Information`
- L567 [jsx-attr:label]: `Employee ID *`
- L568 [jsx-attr:label]: `Job Title`
- L569 [jsx-attr:label]: `Department`
- L571 [jsx-attr:label]: `Role *`
- L576 [jsx-attr:label]: `Date Joined *`
- L579 [jsx-attr:label]: `Branch`
- L580 [jsx-attr:placeholder]: `Select branch`
- L589 [jsx-attr:label]: `Branch`
- L591 [jsx-attr:label]: `Warehouse`
- L596 [jsx-text]: `Account Information`
- L598 [jsx-attr:label]: `Username or Email`
- L599 [jsx-attr:label]: `Temporary Password *`
- L600 [jsx-attr:label]: `Account Status`
- L600 [prop:label]: `Active`
- L600 [prop:label]: `Inactive`
- L605 [jsx-text]: `Cancel`
- L611 [jsx-attr:title]: `Staff Details`
- L622 [jsx-attr:title]: `Personal Information`
- L623 [jsx-attr:title]: `Employment`
- L624 [jsx-attr:title]: `Account`
- L629 [jsx-text]: `Access Permissions (`
- L645 [jsx-text]: `Edit Permissions`
- L653 [jsx-text]: `Reset to Role Defaults`
- L664 [jsx-text]: `Cancel`
- L671 [jsx-text]: `Save Permissions`
- L689 [jsx-text]: `Select permission to add...`
- L702 [jsx-text]: `Add Permission`
- L709 [jsx-text]: `No permissions assigned to this account.`
- L740 [jsx-attr:placeholder]: `Filter permissions (e.g. ACCOUNTING, SALE, TAX)...`
- L755 [jsx-text]: `Select Visible`
- L763 [jsx-text]: `Clear All`
- L799 [jsx-text]: `permission(s) selected. Click &ldquo;Save Permissions&rdquo; to apply.`
- L805 [jsx-text]: `Activity`
- L806 [jsx-text]: `Relevant sales, inventory operations, stock transfers, stock adjustments, and login activity remain preserved through the existing transacti`
- L812 [jsx-attr:title]: `Reset Staff Password`
- L814 [jsx-text]: `Generate or enter a temporary password for`
- L814 [jsx-text]: `. Existing passwords are never displayed.`
- L815 [jsx-attr:label]: `Temporary Password`
- L817 [jsx-text]: `Generate`
- L818 [jsx-text]: `Reset Password`

### frontend/src/components/dashboard/AccountantDashboard.tsx (96)
- L116 [prop:name]: `Gross Sales`
- L122 [prop:description]: `Total revenue before discounts, returns, and taxes`
- L125 [prop:name]: `Less: COGS`
- L134 [prop:description]: `Cost of goods sold (inventory acquisition cost)`
- L137 [prop:name]: `Gross Profit`
- L143 [prop:description]: `Profit remaining after direct inventory costs`
- L146 [prop:name]: `Less: OpEx`
- L155 [prop:description]: `Operational expenses, utilities, payroll, and overhead`
- L158 [prop:name]: `Net Profit`
- L164 [prop:description]: `Final bottom-line net income for the accounting period`
- L189 [jsx-text]: `Financial Stewardship`
- L191 [jsx-text]: `Accountant`
- L194 [jsx-text]: `P&amp;L verification, working capital, cash flows, and inventory accounting`
- L200 [jsx-text]: `Updated`
- L200 [hardcoded-locale-format]: `lastUpdated.toLocaleString`
- L213 [jsx-attr:title]: `Refresh financial data`
- L219 [jsx-text]: `Refresh`
- L232 [jsx-text]: `Financial Permission Required`
- L235 [jsx-text]: `Viewing the Accountant Dashboard requires the`
- L237 [jsx-text]: `FINANCIAL_REPORT_VIEW`
- L239 [jsx-text]: `permission. This ensures confidential profit margins, general ledger balances, and cash flow statements remain restricted to authorised pers`
- L243 [jsx-text]: `Please contact your system administrator to assign financial reporting authorities to your profile.`
- L256 [jsx-text]: `Financial figures could not be loaded`
- L267 [jsx-text]: `Retry`
- L274 [jsx-text]: `AI insights are unavailable. Financial figures remain sourced from backend records.`
- L275 [jsx-text]: `Retry AI`
- L284 [jsx-text]: `Revenue &amp; Profit Performance`
- L288 [hardcoded-locale-format]: `money.salesCount.toLocaleString`
- L288 [jsx-text]: `completed orders ·`
- L289 [hardcoded-locale-format]: `money.itemsSold.toLocaleString`
- L289 [jsx-text]: `items sold`
- L299 [jsx-text]: `Financial figures are unavailable for this reporting period. Retry the request to load persisted data.`
- L304 [jsx-attr:title]: `Gross Sales`
- L311 [jsx-attr:title]: `Net Sales`
- L319 [jsx-attr:title]: `Gross Profit`
- L327 [jsx-attr:title]: `Net Profit`
- L350 [jsx-text]: `Cash Flow &amp; Liquidity`
- L354 [hardcoded-locale-format]: `money.paymentCount.toLocaleString`
- L373 [jsx-text]: `Cash flow is unavailable because the financial source request failed.`
- L378 [jsx-attr:title]: `Cash Received`
- L390 [jsx-attr:title]: `Cash Paid to Suppliers`
- L397 [jsx-attr:title]: `Net Cash Flow`
- L409 [jsx-attr:title]: `Cash Refunded`
- L427 [jsx-text]: `Working Capital Balances (AR &amp; AP)`
- L430 [jsx-text]: `Outstanding trade receivables and supplier payment obligations as of period close`
- L438 [jsx-text]: `Reports Hub`
- L449 [jsx-text]: `Receivables and payables are unavailable because the financial source request failed.`
- L458 [jsx-text]: `Asset (Owed to Us)`
- L461 [jsx-text]: `Accounts Receivable (AR)`
- L472 [jsx-text]: `Total unpaid customer invoices. Uncollected revenue from completed sales delivered on trade credit terms.`
- L482 [jsx-text]: `Liability (Owed by Us)`
- L485 [jsx-text]: `Accounts Payable (AP)`
- L496 [jsx-text]: `Total unpaid supplier invoices for goods already received into warehouses. Short-term commercial liabilities due.`
- L507 [jsx-text]: `Working Capital Standing:`
- L509 [jsx-text]: `AR represents what customers owe us from sales, while AP represents what we owe suppliers for received stock. The net trade balance is`
- L531 [jsx-text]: `Profit &amp; Loss Waterfall (Bridge to Net Profit)`
- L534 [jsx-text]: `Visual margin walk from Gross Sales through COGS and Operating Expenses to Net Profit`
- L540 [jsx-text]: `Positive`
- L543 [jsx-text]: `Cost/Expense`
- L546 [jsx-text]: `Subtotal`
- L554 [jsx-text]: `Profit chart data is unavailable for this period.`
- L619 [jsx-text]: `Gross Sales:`
- L623 [jsx-text]: `COGS:`
- L627 [jsx-text]: `Gross Profit:`
- L632 [jsx-text]: `Operating Expenses:`
- L642 [jsx-text]: `Net Profit:`
- L657 [jsx-text]: `Operating Expense Allocation`
- L660 [jsx-text]: `Overhead expenses, administrative costs, and approved disbursement vouchers`
- L665 [jsx-text]: `Total Operating Expenses`
- L676 [jsx-text]: `Expense breakdown data is unavailable for this period.`
- L717 [jsx-text]: `% of operating expenses`
- L737 [jsx-text]: `Category`
- L738 [jsx-text]: `Amount / Share`
- L774 [jsx-text]: `Based on`
- L785 [jsx-text]: `Total Operating Expenses`
- L791 [jsx-text]: `Operating expense ratio:`
- L797 [jsx-text]: `of Net Sales`
- L803 [jsx-text]: `Recorded Claims`
- L807 [jsx-text]: `approved vouchers`
- L813 [jsx-text]: `Detailed expense category breakdown is compiled in the general ledger. Operating expenses encompass rent, utilities, logistics, maintenance,`
- L829 [jsx-text]: `Inventory Valuation &amp; Stock Loss Stewardship`
- L832 [jsx-text]: `Balance sheet inventory asset valuation, shrinkage losses, and committed purchase orders`
- L836 [jsx-text]: `Balance Sheet`
- L846 [jsx-text]: `Inventory valuation data is unavailable for this period.`
- L852 [jsx-attr:title]: `Inventory Value at Cost`
- L861 [jsx-attr:title]: `Stock Loss & Shrinkage`
- L863 [hardcoded-locale-format]: `money.stockLossUnits.toLocaleString`
- L870 [jsx-attr:title]: `Committed Purchase Orders`
- L884 [jsx-text]: `Inventory Accounting Notes:`
- L886 [jsx-text]: `Physical inventory on hand is valued at weighted-average acquisition cost. Stock losses due to damage, expiry, or shrinkage write down inven`
- L891 [jsx-text]: `Committed purchase orders (`
- L891 [jsx-text]: `) represent outstanding orders placed with suppliers that have not yet arrived and are not yet recognised as Accounts Payable.`
- L913 [jsx-text]: `Limited Trading Activity in Selected Period`
- L916 [jsx-text]: `The figures above are calculated accurately from validated system transactions, but this period contains very few recorded sales orders. Per`
- L935 [jsx-text]: `Accounting Basis &amp; Provenance:`
- L952 [jsx-text]: `AI Financial Insights &amp; Anomaly Detection`

### frontend/src/app/(dashboard)/finance/page.tsx (91)
- L105 [jsx-attr:title]: `Finance & Intelligence Dashboard`
- L106 [jsx-attr:subtitle]: `Real-time financial performance, Ethiopian statutory tax obligations, verified payroll reconciliations, and inventory capital metrics.`
- L116 [jsx-attr:placeholder]: `All Periods`
- L123 [jsx-text]: `Reset`
- L132 [jsx-text]: `Loading financial intelligence and reconciling ledger entries...`
- L139 [jsx-attr:title]: `Net Sales (Revenue)`
- L146 [jsx-attr:title]: `Net Profit (Period)`
- L153 [jsx-attr:title]: `Net VAT Liability`
- L160 [jsx-attr:title]: `Total Employer Payroll Cost`
- L174 [jsx-text]: `Double-Entry Accounting &amp; Ledger Intelligence`
- L177 [jsx-text]: `Audited Chart of Accounts, Journal Invariants, General Ledger balance, and subledger reconciliation.`
- L186 [jsx-text]: `Accountant Workspace`
- L192 [jsx-text]: `Trial Balance &rarr;`
- L199 [jsx-text]: `Trial Balance Status`
- L203 [jsx-text]: `Strict Equilibrium`
- L207 [jsx-text]: `Pending Validation`
- L212 [jsx-text]: `Total Debits =`
- L217 [jsx-text]: `Subledger Reconciliation`
- L224 [jsx-text]: `items verified against GL`
- L229 [jsx-text]: `Standard Chart of Accounts`
- L231 [jsx-text]: `Active Accounts`
- L234 [jsx-text]: `View Chart of Accounts &rarr;`
- L239 [jsx-text]: `Financial Statements`
- L242 [jsx-text]: `P&amp;L`
- L246 [jsx-text]: `Balance Sheet`
- L250 [jsx-text]: `Journals`
- L254 [jsx-text]: `Ledger`
- L267 [jsx-text]: `Tax &amp; Payroll Intelligence`
- L270 [jsx-text]: `Reconciled breakdown of actual tax filings, progressive payroll withholdings, and inventory asset valuations.`
- L278 [jsx-text]: `Tax Dashboard`
- L284 [jsx-text]: `Payroll Dashboard`
- L297 [jsx-text]: `Tax Summary`
- L300 [jsx-text]: `Drill-down &rarr;`
- L306 [jsx-text]: `Taxable Sales`
- L310 [jsx-text]: `Output VAT (15%)`
- L314 [jsx-text]: `Recoverable Input VAT`
- L318 [jsx-text]: `Net VAT Payable`
- L322 [jsx-text]: `Tax Payments Recorded`
- L326 [jsx-text]: `Outstanding Tax Liabilities`
- L330 [jsx-text]: `Estimated Income Tax`
- L342 [jsx-text]: `Payroll Summary`
- L345 [jsx-text]: `Drill-down &rarr;`
- L353 [jsx-text]: `No payroll records have been processed yet.`
- L358 [jsx-text]: `Configure Profiles &amp; Generate Period &rarr;`
- L364 [jsx-text]: `Gross Payroll`
- L368 [jsx-text]: `Employment Tax Withheld (Proc 1395)`
- L372 [jsx-text]: `Employee Pension (7%)`
- L376 [jsx-text]: `Total Deductions`
- L380 [jsx-text]: `Net Payroll Payable`
- L384 [jsx-text]: `Employer Pension (11%)`
- L388 [jsx-text]: `Total Employer Cost`
- L402 [jsx-text]: `Inventory &amp; Business Summary`
- L404 [jsx-text]: `Ledger Metrics`
- L409 [jsx-text]: `Inventory Valuation`
- L413 [jsx-text]: `Cost of Goods Sold (COGS)`
- L417 [jsx-text]: `Net Sales`
- L421 [jsx-text]: `Sales Returns`
- L425 [jsx-text]: `Purchase Totals`
- L429 [jsx-text]: `Recorded Operating Expenses`
- L433 [jsx-text]: `Net Profit`
- L444 [jsx-text]: `Financial Analytics &amp; Statutory Trends (8 Numerical Series)`
- L452 [jsx-text]: `1. Monthly Output VAT vs. Recoverable Input VAT`
- L454 [jsx-text]: `Comparison of 15% VAT on supplies vs. eligible purchase input tax.`
- L475 [jsx-text]: `2. Tax Liabilities vs. Recorded Tax Payments`
- L477 [jsx-text]: `Calculated statutory obligations vs. payments remitted to tax authority.`
- L498 [jsx-text]: `3. Gross Payroll vs. Net Payroll Over Time`
- L500 [jsx-text]: `Total contractual employee earnings vs. net disbursed compensation.`
- L522 [jsx-text]: `4. Employee Income Tax &amp; Pension Trends`
- L524 [jsx-text]: `Statutory progressive employment tax vs. 7% employee and 11% employer pension.`
- L546 [jsx-text]: `5. Employer Payroll Costs Over Time`
- L548 [jsx-text]: `Total company expenditure: Gross salary + 11% mandatory employer pension contribution.`
- L569 [jsx-text]: `6. Monthly Sales, COGS &amp; Gross Profit`
- L571 [jsx-text]: `Inventory sales revenue vs. procurement cost and remaining gross margin.`
- L593 [jsx-text]: `7. Tax &amp; Payroll Liabilities by Status`
- L595 [jsx-text]: `Distribution of liabilities across Draft, Approved, Paid, and Outstanding states.`
- L618 [jsx-text]: `8. Inventory Capital vs. Sales &amp; COGS`
- L620 [jsx-text]: `Warehouse stock valuation vs. commercial outflow and turnover velocity.`
- L646 [jsx-text]: `Receipt Tax Calculator &amp; Verification`
- L649 [jsx-text]: `Verify receipt tax inclusive/exclusive breakdowns before submitting for input tax recovery under Proclamation 1341/2024.`
- L667 [jsx-text]: `Receipt Attachment (Local)`
- L679 [jsx-attr:label]: `Receipt amount (ETB)`
- L689 [jsx-attr:label]: `Tax treatment`
- L691 [prop:label]: `Standard-rated (15% VAT)`
- L692 [prop:label]: `Zero-rated (0% VAT)`
- L693 [prop:label]: `Exempt supply`
- L707 [jsx-text]: `VAT Inclusive`
- L710 [jsx-text]: `Calculate`
- L719 [jsx-text]: `Taxable Base`
- L723 [jsx-text]: `VAT (15%)`
- L727 [jsx-text]: `Total Amount`
- L733 [jsx-text]: `Notice`

### frontend/src/app/(dashboard)/tax/page.tsx (81)
- L147 [jsx-text]: `Upload Receipt &amp; Calculate Tax`
- L150 [jsx-text]: `Upload a receipt image or PDF, enter the total, and the system will calculate the VAT estimate using the current effective Ethiopian tax rul`
- L159 [jsx-text]: `Receipt file (image / PDF)`
- L166 [jsx-attr:alt]: `Receipt preview`
- L175 [jsx-text]: `Click or drag a receipt here`
- L176 [jsx-text]: `JPEG, PNG, or PDF`
- L187 [jsx-text]: `Remove file`
- L196 [jsx-text]: `Receipt total (ETB)`
- L202 [jsx-attr:placeholder]: `e.g. 1150.00`
- L210 [jsx-text]: `Tax treatment`
- L213 [prop:label]: `Standard VAT (15%)`
- L214 [prop:label]: `Zero-rated (0%)`
- L215 [prop:label]: `Exempt`
- L229 [jsx-text]: `VAT already included`
- L235 [jsx-attr:placeholder]: `Receipt name / description`
- L242 [jsx-attr:placeholder]: `Vendor name`
- L254 [jsx-attr:placeholder]: `Notes (optional)`
- L286 [jsx-text]: `Tax Estimate`
- L291 [jsx-text]: `Entered amount`
- L295 [jsx-text]: `Taxable amount`
- L299 [jsx-text]: `VAT amount`
- L303 [jsx-text]: `Total payable`
- L325 [jsx-text]: `No receipts saved yet. Upload a receipt above to start tracking tax.`
- L335 [jsx-text]: `Receipt`
- L336 [jsx-text]: `Vendor`
- L337 [jsx-text]: `Date`
- L338 [jsx-text]: `Total`
- L340 [jsx-text]: `Treatment`
- L341 [jsx-text]: `Accountant`
- L354 [hardcoded-locale-format]: `new Date(r.createdAt).toLocaleDateString`
- L378 [jsx-attr:title]: `Delete receipt`
- L389 [jsx-text]: `Taxable base:`
- L390 [jsx-text]: `VAT inclusive:`
- L391 [jsx-text]: `Currency:`
- L392 [jsx-text]: `AI extracted:`
- L394 [jsx-text]: `Notes:`
- L465 [jsx-attr:title]: `Tax Management`
- L466 [jsx-attr:subtitle]: `VAT estimates from recorded transactions and uploaded receipts. All figures require accountant review before filing.`
- L474 [jsx-attr:title]: `Filter by period`
- L502 [jsx-text]: `Unable to load VAT summary from transactions`
- L503 [jsx-text]: `Start the backend to fetch live data. Receipt upload works independently.`
- L508 [jsx-attr:title]: `Output VAT`
- L515 [jsx-attr:title]: `Eligible Input VAT`
- L522 [jsx-attr:title]: `Estimated Net VAT`
- L529 [jsx-attr:title]: `Receipt VAT total`
- L545 [jsx-text]: `Ethiopian Statutory Tax Liability Breakdown (Proclamation No. 1341/2024 &amp; 979/2016)`
- L549 [jsx-text]: `Next Deadline:`
- L557 [jsx-text]: `Total Sales (Turnover)`
- L561 [jsx-text]: `Taxable Sales (15%)`
- L565 [jsx-text]: `Zero-Rated Supplies`
- L569 [jsx-text]: `Exempt Supplies`
- L573 [jsx-text]: `Output VAT (15%)`
- L577 [jsx-text]: `Recoverable Input VAT`
- L581 [jsx-text]: `Non-Recoverable Input VAT`
- L585 [jsx-text]: `Net VAT Payable / (Credit)`
- L589 [jsx-text]: `Withholding Tax (Deducted)`
- L593 [jsx-text]: `Tax Payments Remitted`
- L597 [jsx-text]: `Outstanding Liabilities`
- L601 [jsx-text]: `Estimated Income Tax (30%)`
- L617 [jsx-text]: `Contributing Transactions &amp; Audit Trail`
- L620 [jsx-text]: `Every underlying sales order, purchase order, return credit note, and tax payment contributing to the liabilities.`
- L624 [jsx-text]: `transactions recorded`
- L630 [jsx-text]: `Loading ledger transaction records...`
- L632 [jsx-text]: `No transactions recorded for the selected period.`
- L638 [jsx-text]: `Type`
- L639 [jsx-text]: `Reference`
- L640 [jsx-text]: `Date`
- L641 [jsx-text]: `Party`
- L642 [jsx-text]: `Gross Total`
- L643 [jsx-text]: `Taxable Base`
- L644 [jsx-text]: `Treatment`
- L645 [jsx-text]: `VAT Amount`
- L646 [jsx-text]: `Status`
- L687 [jsx-text]: `Total receipts revenue`
- L691 [jsx-text]: `Total VAT on receipts`
- L695 [jsx-text]: `Average VAT per receipt`
- L707 [jsx-text]: `VAT trend — recorded transactions (6 months)`
- L742 [jsx-text]: `Saved Receipts`
- L744 [jsx-text]: `receipt`
- L750 [jsx-text]: `Loading receipts…`
- L752 [jsx-text]: `Unable to load receipts. Backend may be unavailable.`

### frontend/src/app/(dashboard)/sales/pos/page.tsx (69)
- L890 [jsx-attr:subtitle]: `Rapid barcode checkout with server-resolved branch and warehouse`
- L900 [jsx-text]: `Refresh context`
- L908 [jsx-text]: `Clear Cart`
- L919 [jsx-text]: `Resolving your selling branch and warehouse...`
- L925 [jsx-text]: `POS context unavailable.`
- L941 [jsx-text]: `Configure default warehouse`
- L950 [jsx-attr:aria-label]: `Select selling branch`
- L960 [jsx-text]: `Select selling branch...`
- L975 [jsx-text]: `Selling Branch:`
- L982 [jsx-text]: `Selling Warehouse:`
- L989 [jsx-text]: `Cashier:`
- L995 [jsx-text]: `Organization:`
- L995 [jsx-text]: `· Currency:`
- L996 [jsx-text]: `· Customer:`
- L996 [jsx-text]: `(assigned by server)`
- L1072 [jsx-text]: `All active products currently have 0 stock in`
- L1083 [jsx-text]: `Product catalog is paused until a valid selling branch and warehouse context is available.`
- L1106 [jsx-text]: `No active products are available in`
- L1110 [jsx-text]: `No products match your search or filter.`
- L1121 [jsx-text]: `Clear search &amp; filters`
- L1150 [jsx-attr:aria-label]: `Sale customer`
- L1162 [jsx-text]: `Walk-in customer`
- L1168 [jsx-text]: `Walk-in customer`
- L1181 [jsx-text]: `Chapa Checkout`
- L1188 [jsx-text]: `Order`
- L1195 [jsx-text]: `Transaction reference:`
- L1200 [jsx-text]: `Expires at:`
- L1200 [hardcoded-locale-format]: `new Date(pendingChapa.reservationExpiresAt).toLocaleTimeString`
- L1213 [jsx-text]: `Resolve checkout safely`
- L1227 [jsx-text]: `Resume Checkout`
- L1268 [jsx-text]: `Verify Status`
- L1307 [jsx-text]: `Cancel`
- L1320 [jsx-text]: `Dismiss`
- L1331 [jsx-text]: `Cart is empty`
- L1332 [jsx-text]: `Select items from the catalog`
- L1382 [jsx-text]: `Subtotal`
- L1387 [jsx-text]: `Discount (%)`
- L1423 [jsx-text]: `Payable Total`
- L1430 [prop:label]: `Cash`
- L1430 [prop:label]: `Bank`
- L1430 [prop:label]: `Chapa`
- L1456 [jsx-attr:placeholder]: `Cash given (ETB)`
- L1463 [jsx-text]: `Change:`
- L1473 [jsx-text]: `Chapa hosted checkout ·`
- L1477 [jsx-attr:placeholder]: `Customer name`
- L1478 [jsx-attr:aria-label]: `Chapa customer name`
- L1485 [jsx-attr:placeholder]: `Customer phone (09XXXXXXXX or 07XXXXXXXX)`
- L1486 [jsx-attr:aria-label]: `Chapa customer phone`
- L1493 [jsx-attr:placeholder]: `Customer email (optional)`
- L1494 [jsx-attr:aria-label]: `Chapa customer email`
- L1500 [jsx-text]: `Continue to Chapa to pay from customer mobile/bank; verified funds settle automatically to your configured Chapa merchant account.`
- L1530 [jsx-attr:title]: `Saved Sales Order`
- L1536 [jsx-text]: `StockFlow Trading PLC`
- L1538 [jsx-text]: `Ref:`
- L1539 [hardcoded-locale-format]: `new Date(receiptOrder.date).toLocaleString`
- L1543 [jsx-text]: `Selling Branch:`
- L1547 [jsx-text]: `Selling Warehouse:`
- L1551 [jsx-text]: `Cashier:`
- L1555 [jsx-text]: `Customer:`
- L1559 [jsx-text]: `Payment:`
- L1577 [jsx-text]: `Subtotal:`
- L1581 [jsx-text]: `Discount:`
- L1586 [jsx-text]: `VAT:`
- L1590 [jsx-text]: `TOTAL:`
- L1594 [jsx-text]: `Change Given:`
- L1599 [jsx-text]: `Thank you for your business!`
- L1614 [jsx-text]: `View Order`
- L1618 [jsx-text]: `Print Receipt`
- L1621 [jsx-text]: `New Transaction`

### frontend/src/components/layout/Sidebar.tsx (69)
- L107 [prop:label]: `Dashboard`
- L109 [prop:label]: `Inventory`
- L111 [prop:label]: `Products`
- L112 [prop:label]: `Categories`
- L113 [prop:label]: `Stock Overview`
- L114 [prop:label]: `Stock Movements`
- L116 [prop:label]: `Adjustments`
- L117 [prop:label]: `Approvals`
- L118 [prop:label]: `Warehouses`
- L119 [prop:label]: `Transfers`
- L123 [prop:label]: `Sales`
- L125 [prop:label]: `New Sale / POS`
- L126 [prop:label]: `Sales Orders`
- L127 [prop:label]: `Approvals`
- L128 [prop:label]: `Customers`
- L132 [prop:label]: `Purchases`
- L134 [prop:label]: `New Purchase`
- L135 [prop:label]: `Purchase Orders`
- L136 [prop:label]: `Returns`
- L137 [prop:label]: `Suppliers`
- L140 [prop:label]: `Human Resources`
- L141 [prop:label]: `CRM & Advanced Sales`
- L142 [prop:label]: `Manufacturing`
- L146 [prop:label]: `Finance`
- L148 [prop:label]: `Finance Overview`
- L149 [prop:label]: `Payments`
- L150 [prop:label]: `Expenses`
- L151 [prop:label]: `Receivables`
- L152 [prop:label]: `Payables`
- L154 [prop:label]: `Profit & Loss`
- L158 [prop:label]: `Accounting`
- L161 [prop:label]: `Accountant Dashboard`
- L162 [prop:label]: `Chart of Accounts`
- L163 [prop:label]: `Journal Entries`
- L164 [prop:label]: `General Ledger`
- L165 [prop:label]: `Trial Balance`
- L166 [prop:label]: `Accountant P&L`
- L167 [prop:label]: `Balance Sheet`
- L168 [prop:label]: `Cash Flow`
- L169 [prop:label]: `Fiscal Periods`
- L170 [prop:label]: `Bank & Cash`
- L171 [prop:label]: `AR/AP Aging & Credit Notes`
- L172 [prop:label]: `Reconciliation`
- L173 [prop:label]: `Tax & Compliance`
- L174 [prop:label]: `Payroll Accounting`
- L178 [prop:label]: `Reports`
- L180 [prop:label]: `Sales Report`
- L181 [prop:label]: `Purchase Report`
- L182 [prop:label]: `Income & Cash Flow`
- L183 [prop:label]: `Inventory Report`
- L184 [prop:label]: `Inventory Value`
- L185 [prop:label]: `Tax Report`
- L186 [prop:label]: `Payroll Report`
- L193 [prop:label]: `Compliance`
- L195 [prop:label]: `Compliance Overview`
- L196 [prop:label]: `Tax Management`
- L197 [prop:label]: `Tax Rules`
- L198 [prop:label]: `Payroll Management`
- L199 [prop:label]: `Payroll Profiles`
- L200 [prop:label]: `Accountant Dashboard`
- L207 [prop:label]: `Intelligence`
- L212 [prop:label]: `Assistant`
- L213 [prop:label]: `Forecast & Alerts`
- L214 [prop:label]: `Model Evaluation`
- L215 [prop:label]: `Assistant Queries`
- L218 [prop:label]: `Staff Management`
- L220 [prop:label]: `Approvals Center`
- L225 [prop:label]: `Audit Logs`
- L226 [prop:label]: `Settings`

### frontend/src/lib/chatbot/roleConfig.ts (67)
- L80 [prop:label]: `Today`
- L81 [prop:label]: `Last 7 days`
- L82 [prop:label]: `This month`
- L83 [prop:label]: `Last month`
- L84 [prop:label]: `All recorded`
- L136 [prop:title]: `Admin AI Assistant`
- L137 [prop:subtitle]: `Full-scope read-only insights across sales, profit, inventory & finance.`
- L140 [prop:placeholder]: `Ask about profit, sales, stock, payables, receivables…`
- L142 [prop:label]: `Full Assistant`
- L143 [prop:label]: `Dashboard`
- L147 [prop:title]: `Manager AI Assistant`
- L148 [prop:subtitle]: `Operational & financial insights from live records.`
- L151 [prop:placeholder]: `Ask about profit, sales, stockouts, suppliers or customers…`
- L153 [prop:label]: `Full Assistant`
- L154 [prop:label]: `Financial Reports`
- L158 [prop:title]: `Supervisor AI Assistant`
- L159 [prop:subtitle]: `Stock levels, stockout risks, slow-moving items & sales lookup.`
- L162 [prop:placeholder]: `Ask about stockouts, slow-moving stock, products or orders…`
- L164 [prop:label]: `Full Assistant`
- L165 [prop:label]: `Sales Approvals`
- L169 [prop:title]: `Accountant AI Assistant`
- L170 [prop:subtitle]: `Profit & loss, cash flow, payables, receivables & inventory valuation.`
- L173 [prop:placeholder]: `Ask about net profit, cash flow, payables, receivables or valuation…`
- L175 [prop:label]: `Full Assistant`
- L176 [prop:label]: `Accountant Desk`
- L180 [prop:title]: `Cashier Assistant`
- L181 [prop:subtitle]: `Answers from live records scoped to your role permissions.`
- L184 [prop:placeholder]: `Ask about products, your sales or stock at the till…`
- L186 [prop:label]: `Full Assistant`
- L187 [prop:label]: `New Sale / POS`
- L188 [prop:label]: `Sales Orders`
- L189 [prop:label]: `Customers`
- L193 [prop:title]: `HR Assistant`
- L194 [prop:subtitle]: `Workforce, payroll and leave insights from live records.`
- L197 [prop:placeholder]: `Ask about payroll, leave, attendance or staff…`
- L199 [prop:label]: `Full Assistant`
- L200 [prop:label]: `Human Resources`
- L201 [prop:label]: `Payroll`
- L205 [prop:title]: `Manufacturing Assistant`
- L206 [prop:subtitle]: `Production orders, bills of materials and component stock.`
- L209 [prop:placeholder]: `Ask about production, BOMs or component stock…`
- L211 [prop:label]: `Full Assistant`
- L212 [prop:label]: `Manufacturing`
- L213 [prop:label]: `Stock Overview`
- L217 [prop:title]: `Inventory Assistant`
- L218 [prop:subtitle]: `Staff AI Assistant is restricted for Inventory Staff; jump to your stock workflows.`
- L221 [prop:placeholder]: `Ask about stock or warehouse movements…`
- L223 [prop:label]: `Stock Overview`
- L224 [prop:label]: `Adjustments`
- L225 [prop:label]: `Transfers`
- L226 [prop:label]: `Inventory Report`
- L230 [prop:title]: `Storekeeper Assistant`
- L231 [prop:subtitle]: `Staff AI Assistant is restricted for Storekeepers; jump to your stock workflows.`
- L234 [prop:placeholder]: `Ask about stock or warehouse movements…`
- L236 [prop:label]: `Stock Overview`
- L237 [prop:label]: `Adjustments`
- L238 [prop:label]: `Transfers`
- L244 [prop:title]: `StockFlow Support`
- L245 [prop:subtitle]: `Ask about products, your orders, returns and payments.`
- L248 [prop:placeholder]: `Ask about a product or your order…`
- L250 [prop:label]: `Full Support Page`
- L261 [prop:title]: `Staff AI Assistant`
- L262 [prop:subtitle]: `Answers from live records scoped to your role.`
- L265 [prop:placeholder]: `Ask about sales, profit, stock or balances…`
- L267 [prop:label]: `Full Assistant`
- L279 [prop:subtitle]: `Answers from live records scoped to your role permissions.`
- L282 [prop:label]: `Full Assistant`

### frontend/src/app/(dashboard)/accountant/page.tsx (66)
- L84 [jsx-text]: `View details`
- L193 [jsx-attr:title]: `Accountant Workspace & Financial Intelligence`
- L194 [jsx-attr:subtitle]: `Double-entry General Ledger, Ethiopian Tax, Payroll, and Audit-Verified Analytics`
- L210 [jsx-text]: `Refresh`
- L217 [jsx-text]: `Journal Entries`
- L240 [jsx-text]: `General Ledger Status:`
- L243 [jsx-text]: `Total Debits:`
- L243 [jsx-text]: `| Total Credits:`
- L251 [jsx-text]: `Inspect Trial Balance`
- L260 [jsx-attr:title]: `Financial Performance & Profitability`
- L265 [jsx-attr:label]: `Net Sales`
- L273 [jsx-attr:label]: `COGS`
- L281 [jsx-attr:label]: `Gross Profit`
- L289 [jsx-attr:label]: `Operating Expenses`
- L297 [jsx-attr:label]: `Payroll Expenses`
- L305 [jsx-attr:label]: `Net Profit / Loss`
- L319 [jsx-attr:title]: `Balance Sheet & Working Capital`
- L324 [jsx-attr:label]: `Total Assets`
- L332 [jsx-attr:label]: `Total Liabilities`
- L340 [jsx-attr:label]: `Total Equity`
- L348 [jsx-attr:label]: `Balance Status`
- L356 [jsx-attr:label]: `Ledger Reconciliation`
- L371 [jsx-attr:title]: `Tax & ERCA Statutory Obligations`
- L376 [jsx-attr:label]: `Output VAT`
- L384 [jsx-attr:label]: `Input VAT Recoverable`
- L392 [jsx-attr:label]: `Net VAT Liability`
- L400 [jsx-attr:label]: `Tax Payments Made`
- L416 [jsx-attr:title]: `Payroll & Employee Cost Accounting`
- L421 [jsx-attr:label]: `Gross Payroll`
- L429 [jsx-attr:label]: `Income Tax Withheld`
- L437 [jsx-attr:label]: `Pension Funds`
- L445 [jsx-attr:label]: `Net Payroll`
- L462 [jsx-text]: `Profit & Loss Summary Breakdown (ETB)`
- L467 [prop:name]: `Net Sales`
- L468 [prop:name]: `COGS`
- L469 [prop:name]: `Gross Profit`
- L470 [prop:name]: `Op. Expenses`
- L471 [prop:name]: `Net Profit`
- L489 [jsx-text]: `Monthly VAT Position & Settlements (ETB)`
- L494 [prop:name]: `Output VAT`
- L495 [prop:name]: `Input VAT`
- L496 [prop:name]: `Net VAT`
- L497 [prop:name]: `Payments`
- L498 [prop:name]: `Outstanding`
- L517 [jsx-attr:title]: `AI Accounting Assistant & Compliance Insights`
- L528 [jsx-text]: `Grounded Ledger Intelligence`
- L538 [jsx-text]: `Key Trends`
- L552 [jsx-text]: `Anomalies & Variances`
- L566 [jsx-text]: `Recommendations`
- L588 [jsx-attr:placeholder]: `Ask the AI Accounting Assistant (e.g. 'Explain our current VAT position' or 'Check inventory reconciliation')...`
- L600 [jsx-text]: `Ask Assistant`
- L607 [jsx-text]: `AI Analysis:`
- L617 [jsx-attr:title]: `Accounting Workspace Navigation`
- L620 [prop:label]: `Chart of Accounts`
- L621 [prop:label]: `Journal Entries`
- L622 [prop:label]: `General Ledger`
- L623 [prop:label]: `Trial Balance`
- L624 [prop:label]: `Profit & Loss Statement`
- L625 [prop:label]: `Balance Sheet`
- L626 [prop:label]: `Subledger Reconciliation`
- L627 [prop:label]: `Tax & Compliance Hub`
- L628 [prop:label]: `Payroll Accounting`
- L629 [prop:label]: `Tax Management`
- L630 [prop:label]: `Payroll Management`
- L631 [prop:label]: `Finance Overview`
- L645 [jsx-text]: `All financial figures are derived from persisted double-entry journal transactions and verified subledgers. Adheres to Ethiopian Proclamatio`

### frontend/src/app/(dashboard)/crm/page.tsx (59)
- L138 [prop:label]: `Lead`
- L139 [prop:label]: `Contact`
- L140 [prop:label]: `Company`
- L141 [prop:label]: `Status`
- L142 [prop:label]: `Expected value`
- L145 [prop:label]: `Opportunity`
- L146 [prop:label]: `Title`
- L147 [prop:label]: `Customer`
- L148 [prop:label]: `Stage`
- L149 [prop:label]: `Amount`
- L150 [prop:label]: `Commission`
- L153 [prop:label]: `Quote`
- L154 [prop:label]: `Opportunity`
- L155 [prop:label]: `Customer`
- L156 [prop:label]: `Status`
- L157 [prop:label]: `Total`
- L158 [prop:label]: `Valid until`
- L161 [prop:label]: `Opportunity`
- L162 [prop:label]: `Sale`
- L163 [prop:label]: `Owner`
- L164 [prop:label]: `Earned`
- L165 [prop:label]: `Status`
- L166 [prop:label]: `Payout reference`
- L171 [jsx-attr:title]: `CRM & Advanced Sales`
- L171 [jsx-attr:subtitle]: `Manage leads, customer-linked opportunities, tax-aware quotations, sales conversion, and manual commission records.`
- L174 [jsx-attr:title]: `Open leads`
- L175 [jsx-attr:title]: `Open opportunities`
- L176 [jsx-attr:title]: `Earned commissions`
- L182 [jsx-text]: `Create lead`
- L183 [jsx-attr:label]: `Contact name`
- L184 [jsx-attr:label]: `Company`
- L185 [jsx-attr:label]: `Email`
- L186 [jsx-attr:label]: `Expected value (ETB)`
- L187 [jsx-attr:label]: `Commission rate (%) for converted opportunity`
- L188 [jsx-text]: `Create lead`
- L193 [jsx-text]: `Create quotation`
- L194 [jsx-attr:label]: `Customer opportunity`
- L194 [jsx-attr:placeholder]: `Select opportunity`
- L195 [jsx-attr:label]: `Product`
- L195 [jsx-attr:placeholder]: `Select product`
- L200 [jsx-attr:label]: `Quantity`
- L201 [jsx-attr:label]: `Unit price (ETB)`
- L202 [jsx-attr:label]: `Discount (ETB)`
- L203 [jsx-attr:label]: `Valid until`
- L204 [jsx-text]: `Tax is calculated from the active backend tax configuration. Selected product:`
- L205 [jsx-text]: `Create quote`
- L210 [jsx-text]: `Lead pipeline`
- L213 [jsx-text]: `Convert`
- L218 [jsx-text]: `Sales opportunities`
- L222 [jsx-text]: `Quotations`
- L226 [jsx-text]: `Mark sent`
- L227 [jsx-text]: `Accept`
- L228 [jsx-text]: `Convert to sale`
- L234 [jsx-text]: `Commissions`
- L238 [jsx-attr:label]: `Manual payout reference`
- L239 [jsx-text]: `Record payout`
- L240 [jsx-text]: `Cancel`
- L245 [jsx-text]: `Record manual payout`
- L248 [jsx-text]: `Payout recording stores the externally completed payout reference; it does not initiate a bank transfer.`

### frontend/src/app/(dashboard)/dashboard/page.tsx (55)
- L208 [jsx-text]: `Active Role:`
- L227 [jsx-text]: `Updating`
- L246 [jsx-attr:title]: `Financial figures could not be loaded`
- L250 [jsx-text]: `The operational figures below are unaffected — only the money is missing.`
- L262 [jsx-text]: `Financial figures need the financial reports permission`
- L265 [jsx-text]: `Sales, costs, margins and balances are restricted to roles that are accountable for them. The operational picture below is still accurate.`
- L278 [jsx-attr:title]: `Net Sales`
- L286 [jsx-attr:title]: `Gross Profit`
- L297 [jsx-attr:title]: `Net Profit`
- L308 [jsx-attr:title]: `Net Cash Flow`
- L321 [jsx-text]: `Very little trading is recorded in this period`
- L324 [jsx-text]: `The figures above are calculated correctly, but they rest on too few transactions to mean much, and percentages built on them will swing wil`
- L342 [jsx-attr:title]: `Analysis could not be produced`
- L346 [jsx-text]: `Every figure above comes from the same records, so they are unaffected — only the forecasts and commentary are missing.`
- L385 [jsx-text]: `Where to go next`
- L389 [jsx-attr:label]: `Income, expenses and cash flow`
- L390 [jsx-attr:label]: `Sales and gross profit`
- L391 [jsx-attr:label]: `Purchases and supplier balances`
- L392 [jsx-attr:label]: `Inventory valuation`
- L393 [jsx-attr:label]: `Stock movements and transfers`
- L395 [jsx-attr:label]: `Profit and loss`
- L485 [prop:label]: `Sales before returns`
- L490 [prop:label]: `Net sales`
- L495 [prop:label]: `Cost of goods sold`
- L500 [prop:label]: `Operating expenses`
- L505 [prop:label]: `Cash received from customers`
- L510 [prop:label]: `Cash paid to suppliers`
- L515 [prop:label]: `Owed by customers`
- L520 [prop:label]: `Owed to suppliers`
- L525 [prop:label]: `Stock at cost`
- L530 [prop:label]: `Ordered, not yet received`
- L547 [jsx-text]: `Where these figures come from`
- L551 [jsx-text]: `sales,`
- L551 [jsx-text]: `units`
- L565 [jsx-text]: `Figure`
- L566 [jsx-text]: `Amount`
- L567 [jsx-text]: `What it counts`
- L609 [jsx-text]: `Stock Alerts`
- L621 [jsx-text]: `Every product is above its reorder level`
- L623 [jsx-text]: `Nothing is out of stock and nothing is running low.`
- L631 [jsx-text]: `OUT OF STOCK (`
- L651 [jsx-text]: `LOW STOCK (`
- L671 [jsx-text]: `See all`
- L751 [jsx-text]: `Warehouse Activity`
- L757 [jsx-text]: `Needs the inventory reporting permission.`
- L762 [jsx-text]: `Warehouse activity could not be loaded.`
- L769 [jsx-text]: `Try again`
- L776 [jsx-text]: `No stock movements recorded in this period.`
- L784 [jsx-text]: `Warehouse`
- L787 [jsx-text]: `on hand`
- L793 [jsx-text]: `in`
- L797 [jsx-text]: `out`
- L800 [jsx-text]: `transferred`
- L808 [jsx-text]: `A transfer moves stock between warehouses the business already owns. It is neither a sale nor a purchase, and it changes no total.`
- L859 [jsx-text]: `Try again`

### frontend/src/app/(dashboard)/reports/inventory/page.tsx (52)
- L36 [prop:label]: `Movement history`
- L41 [prop:label]: `Warehouse transfers`
- L47 [prop:label]: `Adjustments & losses`
- L53 [prop:label]: `Slow-moving`
- L109 [jsx-attr:title]: `Inventory`
- L110 [jsx-attr:subtitle]: `Where stock is, how it got there, and what it is worth — all from the movement ledger`
- L115 [jsx-attr:title]: `Stock at Cost`
- L122 [jsx-attr:title]: `Units on Hand`
- L123 [hardcoded-locale-format]: `units.toLocaleString`
- L129 [jsx-attr:title]: `Unrealised Margin`
- L136 [jsx-attr:title]: `Low or Out of Stock`
- L149 [jsx-text]: `Where the value sits`
- L152 [jsx-text]: `Stock is valued per warehouse at the average cost actually paid there.`
- L158 [jsx-text]: `Nothing is currently held in stock.`
- L172 [hardcoded-locale-format]: `stats.units.toLocaleString`
- L172 [jsx-text]: `units`
- L205 [jsx-attr:title]: `Movement History`
- L209 [prop:label]: `Date`
- L210 [prop:label]: `Type`
- L211 [prop:label]: `Product`
- L212 [prop:label]: `From`
- L213 [prop:label]: `To`
- L214 [prop:label]: `Quantity`
- L215 [prop:label]: `Unit cost`
- L216 [prop:label]: `Reference`
- L217 [prop:label]: `Reason`
- L218 [prop:label]: `Recorded by`
- L225 [jsx-attr:title]: `Warehouse Transfers`
- L229 [prop:label]: `Date`
- L230 [prop:label]: `Product`
- L231 [prop:label]: `From`
- L232 [prop:label]: `To`
- L233 [prop:label]: `Quantity`
- L234 [prop:label]: `Reference`
- L235 [prop:label]: `Recorded by`
- L242 [jsx-attr:title]: `Adjustments, Damage & Expiry`
- L246 [prop:label]: `Date`
- L247 [prop:label]: `Type`
- L248 [prop:label]: `Product`
- L249 [prop:label]: `Warehouse`
- L250 [prop:label]: `Units lost`
- L251 [prop:label]: `Unit cost`
- L252 [prop:label]: `Value lost`
- L253 [prop:label]: `Reason`
- L254 [prop:label]: `Approved by`
- L255 [prop:label]: `Reference`
- L262 [jsx-attr:title]: `Slow-moving Stock`
- L269 [prop:label]: `Product`
- L270 [prop:label]: `On hand`
- L271 [prop:label]: `Unit cost`
- L272 [prop:label]: `Value at cost`
- L273 [prop:label]: `Reorder level`

### frontend/src/app/(dashboard)/accountant/journal/page.tsx (50)
- L88 [call:confirm]: `Are you sure you want to post this journal entry to the general ledger? Once posted, it cannot be edited.`
- L132 [call:alert]: `Total debits must equal total credits before creating a journal entry.`
- L168 [jsx-text]: `You do not have permission to view Journal Entries.`
- L176 [jsx-attr:title]: `Journal Entries`
- L177 [jsx-attr:subtitle]: `Double-entry transaction register with immutable posting and audit controls`
- L182 [jsx-text]: `Sync Operations`
- L187 [jsx-text]: `New Entry`
- L196 [jsx-text]: `Refresh`
- L211 [jsx-text]: `Showing`
- L211 [jsx-text]: `entries`
- L220 [jsx-text]: `All Statuses`
- L221 [jsx-text]: `Posted Only`
- L222 [jsx-text]: `Drafts Only`
- L223 [jsx-text]: `Reversed`
- L237 [jsx-text]: `No journal entries found`
- L239 [jsx-text]: `Click &quot;Sync Operations&quot; to auto-generate journals from completed sales, expenses, and payroll, or create a manual entry.`
- L270 [jsx-text]: `Date:`
- L277 [jsx-text]: `Amount`
- L284 [jsx-text]: `Post`
- L297 [jsx-text]: `Reverse`
- L308 [jsx-text]: `Posted by`
- L308 [jsx-text]: `on`
- L308 [hardcoded-locale-format]: `new Date(e.postedAt!).toLocaleDateString`
- L311 [jsx-text]: `Reversal reason:`
- L322 [jsx-text]: `Account`
- L323 [jsx-text]: `Description`
- L324 [jsx-text]: `Debit (ETB)`
- L325 [jsx-text]: `Credit (ETB)`
- L346 [jsx-text]: `Totals:`
- L361 [jsx-attr:title]: `New Double-Entry Journal`
- L365 [jsx-text]: `Transaction Date *`
- L369 [jsx-text]: `Reference / Voucher`
- L370 [jsx-attr:placeholder]: `e.g. INV-9021, EXP-44`
- L374 [jsx-text]: `Description *`
- L375 [jsx-attr:placeholder]: `Business reason for entry`
- L380 [jsx-text]: `Debit and Credit Lines`
- L381 [jsx-text]: `+ Add Line`
- L393 [jsx-text]: `Select Account *`
- L404 [jsx-attr:placeholder]: `Debit`
- L413 [jsx-attr:placeholder]: `Credit`
- L427 [jsx-text]: `Total Debits:`
- L428 [jsx-text]: `Total Credits:`
- L433 [jsx-text]: `Invariant Balanced`
- L437 [jsx-text]: `Out of balance by`
- L445 [jsx-text]: `Cancel`
- L454 [jsx-attr:title]: `Reverse Posted Entry`
- L457 [jsx-text]: `Reversing this entry will create an auditable reversing journal with inverted debit and credit lines and link it to the original entry.`
- L460 [jsx-text]: `Reason for Reversal *`
- L464 [jsx-attr:placeholder]: `e.g. Erroneous account selection or transaction voided`
- L469 [jsx-text]: `Cancel`

### frontend/src/app/(dashboard)/hr/page.tsx (50)
- L126 [prop:label]: `Employee`
- L127 [prop:label]: `Employee ID`
- L128 [prop:label]: `Date`
- L129 [prop:label]: `Check in`
- L130 [prop:label]: `Check out`
- L131 [prop:label]: `Status`
- L134 [prop:label]: `Employee`
- L135 [prop:label]: `Type`
- L136 [prop:label]: `From`
- L137 [prop:label]: `To`
- L138 [prop:label]: `Status`
- L139 [prop:label]: `Reason`
- L142 [prop:label]: `Employee`
- L143 [prop:label]: `Contract`
- L144 [prop:label]: `Type`
- L145 [prop:label]: `Start date`
- L146 [prop:label]: `End date`
- L147 [prop:label]: `Status`
- L152 [jsx-attr:title]: `Human Resources`
- L152 [jsx-attr:subtitle]: `Attendance, leave requests, employee contracts, and payroll remain linked to staff records.`
- L155 [jsx-attr:title]: `Employees`
- L156 [jsx-attr:title]: `Attendance today`
- L157 [jsx-attr:title]: `Pending leave`
- L158 [jsx-attr:title]: `Active contracts`
- L164 [jsx-text]: `Record attendance`
- L165 [jsx-attr:label]: `Employee`
- L165 [jsx-attr:placeholder]: `Select employee`
- L166 [jsx-attr:label]: `Status`
- L168 [jsx-attr:label]: `Check in`
- L169 [jsx-attr:label]: `Check out`
- L171 [jsx-text]: `Save attendance`
- L176 [jsx-text]: `Submit leave request`
- L177 [jsx-attr:label]: `Employee`
- L177 [jsx-attr:placeholder]: `Select employee`
- L178 [jsx-attr:label]: `Leave type`
- L180 [jsx-attr:label]: `Start date`
- L181 [jsx-attr:label]: `End date`
- L183 [jsx-attr:label]: `Reason`
- L184 [jsx-text]: `Submit request`
- L189 [jsx-text]: `Record employment contract`
- L190 [jsx-attr:label]: `Employee`
- L190 [jsx-attr:placeholder]: `Select employee`
- L191 [jsx-attr:label]: `Contract type`
- L192 [jsx-attr:label]: `Start date`
- L193 [jsx-text]: `Save contract`
- L198 [jsx-text]: `Attendance records`
- L202 [jsx-text]: `Leave requests`
- L206 [jsx-text]: `Approve`
- L207 [jsx-text]: `Reject`
- L213 [jsx-text]: `Employment contracts`

### frontend/src/app/(dashboard)/sales/returns/page.tsx (47)
- L46 [prop:label]: `Damaged goods`
- L47 [prop:label]: `Wrong item supplied`
- L48 [prop:label]: `Not as described`
- L49 [prop:label]: `Changed mind`
- L50 [prop:label]: `Expired`
- L51 [prop:label]: `Other`
- L197 [prop:label]: `Return`
- L204 [prop:label]: `Against sale`
- L209 [prop:label]: `Date`
- L214 [prop:label]: `Reason`
- L219 [prop:label]: `Status`
- L229 [jsx-text]: `Details`
- L239 [jsx-text]: `Returns could not be loaded. That is a failure to reach the server, not an absence of returns.`
- L243 [jsx-text]: `Try again`
- L254 [jsx-attr:title]: `Sales Returns`
- L255 [jsx-attr:subtitle]: `Returns are documents on the server. Raising one changes nothing until it is approved.`
- L262 [jsx-text]: `Raise a return`
- L269 [jsx-text]: `Show`
- L274 [prop:label]: `All returns`
- L275 [prop:label]: `Awaiting approval`
- L276 [prop:label]: `Approved`
- L277 [prop:label]: `Rejected`
- L296 [jsx-text]: `No sales returns recorded. This is an empty answer, not a missing one.`
- L302 [jsx-attr:title]: `Raise a sales return`
- L305 [jsx-attr:label]: `Against which sale`
- L314 [prop:label]: `No sale has anything returnable`
- L326 [jsx-text]: `What is being returned`
- L341 [jsx-text]: `of`
- L341 [jsx-text]: `still returnable ·`
- L342 [jsx-text]: `each`
- L370 [jsx-attr:label]: `Reason`
- L377 [jsx-attr:label]: `Notes (optional)`
- L383 [jsx-text]: `Raising a return records the request only. Stock is not restocked and no refund is paid until somebody with approval permission accepts it.`
- L389 [jsx-text]: `Cancel`
- L400 [jsx-text]: `Raise return`
- L415 [jsx-attr:label]: `Against sale`
- L416 [jsx-attr:label]: `Status`
- L417 [jsx-attr:label]: `Reason`
- L419 [jsx-attr:label]: `Date`
- L428 [jsx-text]: `Item`
- L429 [jsx-text]: `Qty`
- L430 [jsx-text]: `Unit`
- L431 [jsx-text]: `Value`
- L469 [jsx-text]: `Reject`
- L475 [jsx-text]: `Approve and restock`
- L480 [jsx-text]: `This return is awaiting approval from somebody who holds that permission. Nothing about it is decided yet.`
- L487 [jsx-text]: `This return has already been`

### frontend/src/components/dashboard/CashierDashboard.tsx (47)
- L122 [jsx-text]: `Cashier Station:`
- L129 [jsx-text]: `Branch:`
- L134 [jsx-text]: `Real-time shift summary and sales orders for today (`
- L134 [jsx-text]: `). All metrics reflect verified persisted records.`
- L158 [jsx-text]: `Today&apos;s shift summary could not be retrieved`
- L172 [jsx-text]: `Today&apos;s Shift Metrics (Persisted Records)`
- L182 [jsx-attr:title]: `Completed Sales`
- L191 [jsx-attr:title]: `Gross Sales`
- L200 [jsx-attr:title]: `Net Sales`
- L209 [jsx-attr:title]: `Amount Collected`
- L222 [jsx-attr:title]: `Average Order Value`
- L231 [jsx-attr:title]: `Discounts Given`
- L240 [jsx-attr:title]: `Sales Returns`
- L249 [jsx-attr:title]: `Pending & Voids`
- L265 [jsx-text]: `AI-Assisted Sales Forecasting & Performance Insights`
- L269 [jsx-text]: `Model:`
- L269 [jsx-text]: `• Historical:`
- L270 [jsx-text]: `days (`
- L270 [jsx-text]: `orders)`
- L288 [jsx-text]: `Expected Remaining Today`
- L302 [jsx-text]: `Projected Full Day Total`
- L308 [jsx-text]: `Observed so far:`
- L316 [jsx-text]: `Next Business Day Forecast`
- L322 [jsx-text]: `Target: ~`
- L322 [jsx-text]: `completed orders`
- L330 [jsx-text]: `AOV Benchmark`
- L336 [jsx-text]: `Historical baseline:`
- L348 [jsx-text]: `AI Shift Analysis & Trends`
- L362 [jsx-text]: `No written analysis is available for this period. The figures above are still calculated from your recorded sales.`
- L370 [jsx-text]: `Baseline Performance`
- L379 [jsx-text]: `Peak Rush Hours`
- L388 [jsx-text]: `High-Velocity Product Demand`
- L397 [jsx-text]: `Actionable Cashier Recommendation`
- L405 [jsx-text]: `Reliability:`
- L420 [jsx-text]: `Trending Items (Velocity Shift)`
- L422 [jsx-text]: `14-Day Velocity`
- L428 [jsx-text]: `Product trend history requires at least 14 days of logged line items.`
- L442 [jsx-text]: `SKU:`
- L442 [jsx-text]: `units recently (vs`
- L442 [jsx-text]: `prior)`
- L476 [jsx-text]: `Hourly Sales: Today vs Historical Shift Average`
- L480 [jsx-text]: `Peak times:`
- L516 [jsx-text]: `Payment Methods`
- L522 [jsx-text]: `No payment transactions recorded today yet.`
- L576 [jsx-text]: `7-Day Operational Sales Trajectory (With 80% Prediction Confidence Bounds)`
- L578 [jsx-text]: `Deterministic Holt-Winters / Daily Pattern`
- L639 [jsx-attr:title]: `Today's Shift Sales Orders`

### frontend/src/app/(dashboard)/purchases/returns/page.tsx (46)
- L41 [prop:label]: `Damaged in transit`
- L42 [prop:label]: `Wrong item supplied`
- L43 [prop:label]: `Not as described`
- L44 [prop:label]: `Over-ordered`
- L45 [prop:label]: `Expired`
- L46 [prop:label]: `Quality below standard`
- L47 [prop:label]: `Other`
- L194 [prop:label]: `Return`
- L201 [prop:label]: `Against order`
- L206 [prop:label]: `Date`
- L211 [prop:label]: `Reason`
- L216 [prop:label]: `Status`
- L226 [jsx-text]: `Details`
- L251 [jsx-text]: `Returns could not be loaded`
- L258 [jsx-text]: `Try again`
- L263 [jsx-text]: `Retrying will not change this result.`
- L274 [jsx-attr:title]: `Purchase Returns`
- L275 [jsx-attr:subtitle]: `Goods going back to a supplier. Raising one changes nothing until it is approved.`
- L282 [jsx-text]: `Raise a return`
- L289 [jsx-text]: `Show`
- L294 [prop:label]: `All returns`
- L295 [prop:label]: `Awaiting approval`
- L296 [prop:label]: `Approved`
- L297 [prop:label]: `Rejected`
- L316 [jsx-text]: `No purchase returns recorded. This is an empty answer, not a missing one.`
- L322 [jsx-attr:title]: `Raise a purchase return`
- L325 [jsx-attr:label]: `Against which purchase order`
- L334 [prop:label]: `No order has anything returnable`
- L346 [jsx-text]: `What is going back`
- L360 [jsx-text]: `of`
- L389 [jsx-attr:label]: `Reason`
- L396 [jsx-attr:label]: `Notes (optional)`
- L402 [jsx-text]: `Raising a return records the request only. Stock stays in the warehouse and the supplier is not credited until somebody with approval permis`
- L409 [jsx-text]: `Cancel`
- L420 [jsx-text]: `Raise return`
- L435 [jsx-attr:label]: `Against order`
- L438 [jsx-attr:label]: `Status`
- L440 [jsx-attr:label]: `Reason`
- L444 [jsx-attr:label]: `Date`
- L455 [jsx-text]: `Item`
- L456 [jsx-text]: `Qty`
- L457 [jsx-text]: `Value`
- L492 [jsx-text]: `Reject`
- L498 [jsx-text]: `Approve and write off`
- L503 [jsx-text]: `This return is awaiting approval from somebody who holds that permission. Nothing about it is decided yet.`
- L510 [jsx-text]: `This return has already been`

### frontend/src/app/(dashboard)/compliance/page.tsx (43)
- L114 [jsx-text]: `Critical`
- L116 [jsx-text]: `High`
- L118 [jsx-text]: `Medium`
- L120 [jsx-text]: `Low`
- L128 [jsx-text]: `Compliant (`
- L135 [jsx-text]: `Action Required (`
- L141 [jsx-text]: `High Risk (`
- L151 [jsx-attr:title]: `AI Compliance & Regulatory Oversight`
- L152 [jsx-attr:subtitle]: `Real-time compliance monitoring, statutory filing alerts, and AI-assisted regulatory audit for Ethiopian Tax & Labor laws.`
- L162 [jsx-attr:placeholder]: `All Periods`
- L169 [jsx-text]: `Clear`
- L180 [jsx-text]: `Refresh`
- L190 [jsx-text]: `Overall Status`
- L205 [jsx-attr:title]: `Outstanding Tax Liability`
- L213 [jsx-attr:title]: `Unpaid Payroll Liability`
- L223 [jsx-text]: `Next Statutory Deadline`
- L231 [jsx-text]: `Monthly Ethiopian tax &amp; pension filing deadline`
- L247 [jsx-text]: `AI Regulatory &amp; Compliance Auditor`
- L250 [jsx-text]: `Grounded analysis of actual VAT filings, payroll withholdings, and Proclamation rules.`
- L261 [jsx-text]: `Run Comprehensive Audit`
- L270 [jsx-text]: `Risk Assessment:`
- L273 [jsx-text]: `Engine:`
- L277 [hardcoded-locale-format]: `new Date(aiAnalyzeMutation.data.timestamp).toLocaleTimeString`
- L283 [jsx-text]: `Executive Summary`
- L293 [jsx-text]: `Prioritized Action Roadmap`
- L314 [jsx-text]: `Ask the Compliance Assistant about Ethiopian Tax / Labor Law &amp; Internal Records:`
- L354 [jsx-text]: `Grounding: verified database records`
- L355 [jsx-text]: `Source:`
- L364 [jsx-text]: `Analyzing compliance records and citing Ethiopian proclamations...`
- L374 [jsx-attr:placeholder]: `Ask a question regarding VAT, progressive employment tax, pension, or overdue items...`
- L382 [jsx-text]: `Ask`
- L395 [jsx-text]: `Compliance Findings &amp; Audit Trail (`
- L398 [jsx-text]: `Deterministic anomalies detected across VAT reconciliation, payroll finalization, and statutory rules.`
- L405 [jsx-text]: `Category:`
- L422 [jsx-text]: `Severity:`
- L443 [jsx-text]: `Scanning database records and evaluating compliance rules...`
- L449 [jsx-text]: `No Compliance Findings Matching Filters`
- L452 [jsx-text]: `All inspected records and statutory conditions satisfy the current criteria.`
- L473 [jsx-text]: `Human Approval Required`
- L485 [jsx-text]: `Exposure / Amount:`
- L488 [jsx-text]: `Period:`
- L507 [jsx-text]: `Recommended Corrective Action:`
- L518 [jsx-text]: `Contributing Source Records:`

### frontend/src/app/(dashboard)/manufacturing/page.tsx (43)
- L119 [prop:label]: `BOM`
- L120 [prop:label]: `Finished product`
- L121 [prop:label]: `Version`
- L122 [prop:label]: `Batch size`
- L123 [prop:label]: `Status`
- L124 [prop:label]: `Components`
- L127 [prop:label]: `Order`
- L128 [prop:label]: `Finished product`
- L129 [prop:label]: `Warehouse`
- L130 [prop:label]: `Target`
- L131 [prop:label]: `Completed`
- L132 [prop:label]: `Material cost`
- L133 [prop:label]: `Status`
- L134 [prop:label]: `Due date`
- L139 [jsx-attr:title]: `Manufacturing`
- L139 [jsx-attr:subtitle]: `Versioned discrete bills of material and production orders post component consumption and finished-stock receipts to the warehouse ledger.`
- L142 [jsx-attr:title]: `Active BOMs`
- L143 [jsx-attr:title]: `Open production orders`
- L144 [jsx-attr:title]: `Completed orders`
- L151 [jsx-text]: `Create bill of material`
- L152 [jsx-attr:label]: `Finished product`
- L152 [jsx-attr:placeholder]: `Select output product`
- L154 [jsx-attr:label]: `BOM name`
- L155 [jsx-attr:label]: `Batch size`
- L160 [jsx-attr:placeholder]: `Select component`
- L165 [jsx-attr:label]: `Quantity per batch`
- L169 [jsx-text]: `Remove`
- L173 [jsx-text]: `Add component`
- L176 [jsx-text]: `Save BOM`
- L185 [jsx-text]: `Plan production order`
- L186 [jsx-attr:label]: `Active BOM`
- L186 [jsx-attr:placeholder]: `Select BOM`
- L187 [jsx-attr:label]: `Warehouse`
- L187 [jsx-attr:placeholder]: `Select warehouse`
- L188 [jsx-attr:label]: `Production quantity`
- L191 [jsx-attr:label]: `Expected completion date`
- L192 [jsx-text]: `Create production order`
- L197 [jsx-text]: `You have read-only access to manufacturing. Inventory adjustment permission is required to create or complete production orders.`
- L200 [jsx-text]: `Bills of material`
- L204 [jsx-text]: `Production orders`
- L208 [jsx-text]: `Start`
- L209 [jsx-text]: `Complete`
- L210 [jsx-text]: `Cancel`

### frontend/src/app/(dashboard)/accountant/reconciliation/page.tsx (42)
- L93 [jsx-text]: `Reconciled`
- L99 [jsx-text]: `Discrepancy`
- L105 [jsx-text]: `Pending Disbursement`
- L111 [jsx-text]: `Investigate`
- L122 [jsx-attr:title]: `Reconciliation Workflow`
- L123 [jsx-attr:subtitle]: `Cross-verify subledger transactions (Sales, Expenses, VAT, Payroll) with the General Ledger`
- L128 [jsx-text]: `As of Date:`
- L144 [jsx-text]: `Refresh`
- L152 [jsx-text]: `Export CSV`
- L168 [jsx-text]: `Items Verified`
- L172 [jsx-text]: `Across VAT, Payroll & Subledgers`
- L176 [jsx-text]: `Discrepancy Count`
- L180 [jsx-text]: `Items requiring investigation`
- L184 [jsx-text]: `Net Discrepancy Amount`
- L188 [jsx-text]: `Subledger variance to GL`
- L192 [jsx-text]: `Review Status`
- L196 [jsx-text]: `Fully Reconciled`
- L200 [jsx-text]: `Attention Needed`
- L204 [jsx-text]: `As of`
- L214 [jsx-attr:placeholder]: `Search reference, description, category...`
- L222 [jsx-text]: `Category:`
- L228 [jsx-text]: `All Categories`
- L236 [jsx-text]: `Status:`
- L242 [jsx-text]: `All Statuses`
- L243 [jsx-text]: `Reconciled`
- L244 [jsx-text]: `Discrepancy`
- L245 [jsx-text]: `Pending Disbursement`
- L246 [jsx-text]: `Investigate`
- L256 [jsx-text]: `Reconciliation Items (`
- L259 [jsx-text]: `Subledger items matched against corresponding general ledger accounts and verified for balanced postings.`
- L266 [jsx-text]: `Verifying reconciliation items...`
- L279 [jsx-text]: `Category`
- L280 [jsx-text]: `Reference`
- L281 [jsx-text]: `Description`
- L282 [jsx-text]: `Expected (Subledger)`
- L283 [jsx-text]: `Actual (GL)`
- L284 [jsx-text]: `Variance`
- L285 [jsx-text]: `Status`
- L286 [jsx-text]: `Notes & Next Actions`
- L329 [jsx-text]: `Need to reconcile recent sales or purchases?`
- L331 [jsx-text]: `Sync operational transactions in Journal Entries`
- L336 [jsx-text]: `View Trial Balance Equilibrium`

### frontend/src/app/(dashboard)/payroll/page.tsx (41)
- L29 [jsx-text]: `No payroll items in this period.`
- L35 [jsx-text]: `Employee`
- L36 [jsx-text]: `Department`
- L37 [jsx-text]: `Gross`
- L38 [jsx-text]: `Income tax`
- L39 [jsx-text]: `Emp. pension`
- L40 [jsx-text]: `Empr. pension`
- L41 [jsx-text]: `Net pay`
- L42 [jsx-text]: `Breakdown`
- L165 [jsx-text]: `Loading items…`
- L172 [jsx-text]: `Payroll amounts have not been calculated. Verify the effective tax and pension rules, then create this period again.`
- L175 [jsx-text]: `Rule snapshot:`
- L237 [jsx-text]: `Payroll data is restricted to users with payroll summary access.`
- L245 [jsx-attr:title]: `Payroll Management`
- L246 [jsx-attr:subtitle]: `Draft payroll uses effective-dated Ethiopian tax and pension rules. Finalisation requires all active rules to be verified by an authorised a`
- L251 [jsx-text]: `Employee profiles →`
- L269 [jsx-text]: `No payroll records have been generated yet.`
- L269 [jsx-text]: `Authentic metrics are derived strictly from persisted records. Configure employee payroll profiles to start.`
- L276 [jsx-text]: `Setup Employee Profiles`
- L285 [jsx-text]: `Unable to load payroll dashboard. Start the backend and ensure payroll profiles exist.`
- L290 [jsx-attr:title]: `Gross payroll`
- L297 [jsx-attr:title]: `Net payroll`
- L304 [jsx-attr:title]: `Employment income tax`
- L311 [jsx-attr:title]: `Total employer cost`
- L323 [jsx-text]: `Payroll Periods`
- L325 [jsx-text]: `Expand a period to view per-employee breakdown. Finalisation requires all effective tax rules to be in VERIFIED status.`
- L331 [jsx-text]: `Loading periods…`
- L334 [jsx-text]: `Unable to load payroll periods. Backend may be unavailable.`
- L338 [jsx-text]: `No payroll periods yet.`
- L340 [jsx-text]: `First`
- L340 [jsx-text]: `, then create a period above.`
- L349 [jsx-text]: `Period`
- L350 [jsx-text]: `Status`
- L351 [jsx-text]: `Gross`
- L352 [jsx-text]: `Income tax`
- L353 [jsx-text]: `Employee pension`
- L354 [jsx-text]: `Net pay`
- L355 [jsx-text]: `Employer cost`
- L356 [jsx-text]: `Actions`
- L370 [jsx-text]: `Ethiopian payroll compliance note:`
- L370 [jsx-text]: `Employment income tax uses the progressive brackets from Proclamation No. 1395/2025. Employee pension is 7 % and employer pension is 11 % of`

### frontend/src/app/(dashboard)/accountant/chart-of-accounts/page.tsx (40)
- L98 [jsx-text]: `You do not have permission to view the Chart of Accounts.`
- L106 [jsx-attr:title]: `Chart of Accounts`
- L107 [jsx-attr:subtitle]: `Configurable accounts hierarchy with real-time debit/credit balances`
- L112 [jsx-text]: `New Account`
- L121 [jsx-text]: `Refresh`
- L139 [jsx-attr:placeholder]: `Search by code or account name...`
- L152 [jsx-text]: `All Categories`
- L153 [jsx-text]: `Assets`
- L154 [jsx-text]: `Liabilities`
- L155 [jsx-text]: `Equity`
- L156 [jsx-text]: `Revenue`
- L157 [jsx-text]: `Expenses`
- L167 [jsx-text]: `Code`
- L168 [jsx-text]: `Account Name`
- L169 [jsx-text]: `Category`
- L170 [jsx-text]: `Sub-Category`
- L171 [jsx-text]: `Balance (ETB)`
- L172 [jsx-text]: `Type`
- L173 [jsx-text]: `Status`
- L187 [jsx-text]: `No accounts found matching your criteria.`
- L209 [jsx-text]: `System`
- L211 [jsx-text]: `Custom`
- L217 [jsx-text]: `Active`
- L220 [jsx-text]: `Inactive`
- L231 [jsx-attr:title]: `Create New Account`
- L234 [jsx-text]: `Account Code *`
- L238 [jsx-attr:placeholder]: `e.g. 1030`
- L243 [jsx-text]: `Account Name *`
- L247 [jsx-attr:placeholder]: `e.g. Petty Cash Register`
- L252 [jsx-text]: `Category *`
- L258 [jsx-text]: `ASSET`
- L259 [jsx-text]: `LIABILITY`
- L260 [jsx-text]: `EQUITY`
- L261 [jsx-text]: `REVENUE`
- L262 [jsx-text]: `EXPENSE`
- L266 [jsx-text]: `Sub-Category`
- L270 [jsx-attr:placeholder]: `e.g. CURRENT_ASSET, OPERATING_EXPENSE`
- L274 [jsx-text]: `Description`
- L278 [jsx-attr:placeholder]: `Optional notes or purpose`
- L282 [jsx-text]: `Cancel`

### frontend/src/app/(dashboard)/payments/chapa/return/page.tsx (40)
- L123 [jsx-attr:title]: `Chapa payment`
- L123 [jsx-attr:subtitle]: `Verified result from StockFlow`
- L130 [jsx-text]: `Verifying payment with Chapa…`
- L135 [jsx-attr:title]: `No transaction reference`
- L137 [jsx-text]: `We couldn't find a transaction reference in the return URL. If you completed a payment, check the payment ledger; otherwise return to the sa`
- L145 [jsx-attr:title]: `Payment received — reconciliation required`
- L146 [jsx-text]: `RECONCILIATION REQUIRED`
- L152 [jsx-attr:label]: `Amount captured`
- L153 [jsx-attr:label]: `Currency`
- L154 [jsx-attr:label]: `Transaction reference`
- L155 [jsx-attr:label]: `Sale payment status`
- L159 [jsx-attr:title]: `Payment verified`
- L160 [jsx-text]: `COMPLETED`
- L162 [jsx-attr:label]: `Amount`
- L163 [jsx-attr:label]: `Currency`
- L164 [jsx-attr:label]: `Transaction reference`
- L165 [jsx-attr:label]: `Sale payment status`
- L167 [jsx-attr:label]: `Amount paid`
- L171 [jsx-attr:label]: `Outstanding`
- L180 [jsx-attr:title]: `Payment pending`
- L181 [jsx-text]: `PENDING`
- L183 [jsx-text]: `No payment has been recorded. Wait a moment and retry, or check again from the payment ledger.`
- L187 [jsx-text]: `Retry verification`
- L193 [jsx-attr:title]: `Verification unavailable`
- L195 [jsx-text]: `We couldn't reach Chapa to verify right now. Your payment status is preserved as pending; no payment was recorded. Please retry.`
- L199 [jsx-text]: `Retry verification`
- L205 [jsx-attr:title]: `Payment cancelled`
- L206 [jsx-text]: `CANCELLED`
- L210 [jsx-text]: `Check again`
- L215 [jsx-attr:title]: `Payment expired`
- L216 [jsx-text]: `EXPIRED`
- L224 [jsx-attr:title]: `Payment not completed`
- L230 [jsx-text]: `Check again`
- L236 [jsx-attr:title]: `Could not verify`
- L239 [jsx-text]: `Retry`
- L246 [jsx-text]: `Reference:`
- L254 [jsx-text]: `Back to POS`
- L258 [jsx-text]: `Back to sale`
- L262 [jsx-text]: `Payment ledger`
- L265 [jsx-text]: `Back to sales`

### frontend/src/app/(dashboard)/accountant/banking/page.tsx (39)
- L130 [jsx-attr:title]: `Cash & Bank Management`
- L130 [jsx-attr:subtitle]: `Manage cash/bank accounts, transfers, GL postings, and statement reconciliation`
- L145 [jsx-text]: `Select Account`
- L154 [jsx-text]: `New Cash / Bank Account`
- L157 [jsx-attr:label]: `Account Name`
- L158 [jsx-attr:label]: `Account Number`
- L159 [jsx-attr:label]: `Bank / Institution`
- L159 [jsx-attr:placeholder]: `CBE / Telebirr / Safe`
- L161 [jsx-attr:label]: `Type`
- L165 [prop:label]: `Bank Account`
- L166 [prop:label]: `Cash Register`
- L167 [prop:label]: `Mobile Money`
- L170 [jsx-attr:label]: `Opening Balance (ETB)`
- L171 [jsx-text]: `Create Account`
- L178 [jsx-text]: `Record Receipt / Disbursement / Transfer`
- L182 [jsx-attr:label]: `Transaction Type`
- L186 [prop:label]: `Receipt / Deposit`
- L187 [prop:label]: `Disbursement / Fee`
- L188 [prop:label]: `Inter-Account Transfer`
- L191 [jsx-attr:label]: `Amount (ETB)`
- L194 [jsx-attr:label]: `Destination Account`
- L197 [jsx-attr:placeholder]: `Select target account`
- L201 [jsx-attr:label]: `Reference`
- L201 [jsx-attr:placeholder]: `Optional`
- L202 [jsx-attr:label]: `Description`
- L203 [jsx-text]: `Post to Bank &amp; GL`
- L213 [jsx-text]: `Transactions`
- L216 [jsx-text]: `No bank transactions yet.`
- L221 [jsx-text]: `Date`
- L221 [jsx-text]: `Type`
- L221 [jsx-text]: `Ref`
- L221 [jsx-text]: `Amount`
- L221 [jsx-text]: `Cleared`
- L241 [jsx-text]: `Bank Statement Reconciliation`
- L244 [jsx-attr:label]: `Statement Date`
- L245 [jsx-attr:label]: `Statement Ending Balance`
- L246 [jsx-text]: `Reconcile`
- L252 [jsx-text]: `· Stmt:`
- L252 [jsx-text]: `· Book:`

### frontend/src/app/(dashboard)/accountant/payroll/page.tsx (37)
- L56 [jsx-text]: `Access Restricted`
- L57 [jsx-text]: `You need PAYROLL_SUMMARY_VIEW or ACCOUNTING_VIEW permission to access this page.`
- L65 [jsx-attr:title]: `Payroll & Employee Cost Accounting`
- L66 [jsx-attr:subtitle]: `Gross compensation, employment tax withholding, private & public pension obligations`
- L75 [jsx-text]: `Refresh`
- L82 [jsx-text]: `Manage Payroll`
- L98 [jsx-text]: `Gross Payroll`
- L102 [jsx-text]: `active employees`
- L107 [jsx-text]: `Employment Tax Withheld`
- L111 [jsx-text]: `Schedule A progressive tax brackets`
- L116 [jsx-text]: `Total Pension Fund`
- L123 [jsx-text]: `Emp:`
- L123 [jsx-text]: `(7%) + Org:`
- L129 [jsx-text]: `Net Take-Home Pay`
- L133 [jsx-text]: `Total employer cost:`
- L144 [jsx-text]: `Payroll Run & Calculation`
- L148 [jsx-text]: `Process monthly payroll runs, compute net pay, verify statutory deductions, and mark disbursement.`
- L151 [jsx-text]: `Go to Payroll Management`
- L160 [jsx-text]: `Employee Profiles & Compensation`
- L164 [jsx-text]: `View staff basic salaries, taxable/non-taxable allowances, pension participation, and bank payout details.`
- L167 [jsx-text]: `View Staff Profiles`
- L176 [jsx-text]: `Payroll Reports & Analytics`
- L180 [jsx-text]: `Detailed monthly payroll breakdowns, ERCA withholding reports, pension declaration schedules, and CSV exports.`
- L183 [jsx-text]: `View Payroll Reports`
- L192 [jsx-text]: `Processed Payroll Periods (`
- L195 [jsx-text]: `Historical payroll periods and GL sync status.`
- L201 [jsx-text]: `No payroll periods recorded. Visit`
- L201 [jsx-text]: `Payroll Management`
- L201 [jsx-text]: `to generate a period.`
- L208 [jsx-text]: `Period`
- L209 [jsx-text]: `Status`
- L210 [jsx-text]: `Gross Pay`
- L211 [jsx-text]: `Income Tax`
- L212 [jsx-text]: `Pension (7%+11%)`
- L213 [jsx-text]: `Net Pay`
- L214 [jsx-text]: `Action`
- L250 [jsx-text]: `Details`

### frontend/src/app/(dashboard)/finance/payables/page.tsx (37)
- L192 [prop:label]: `Supplier`
- L209 [prop:label]: `Orders`
- L214 [prop:label]: `Ordered`
- L217 [prop:label]: `Paid`
- L220 [prop:label]: `Owed`
- L229 [prop:label]: `Due`
- L242 [prop:label]: `Purchase order`
- L243 [prop:label]: `Supplier`
- L244 [prop:label]: `Receipt status`
- L245 [prop:label]: `Order total`
- L246 [prop:label]: `Paid`
- L249 [prop:label]: `Unpaid balance`
- L258 [prop:label]: `Due`
- L281 [jsx-attr:title]: `Payables`
- L282 [jsx-attr:subtitle]: `Balances on goods already received, computed server-side from the purchase ledger`
- L287 [jsx-text]: `Balances as at`
- L300 [jsx-attr:title]: `Total Owed`
- L307 [jsx-attr:title]: `Overdue`
- L314 [jsx-attr:title]: `Suppliers Owed`
- L321 [jsx-attr:title]: `Orders Past Due`
- L337 [jsx-text]: `Record payment`
- L343 [jsx-text]: `Unpaid received purchase orders`
- L354 [jsx-text]: `Pay this order`
- L365 [jsx-text]: `Nothing is owed to suppliers as at`
- L365 [jsx-text]: `. Only goods that have been received appear here — an order still in transit is neither stock nor a payable.`
- L380 [jsx-text]: `Total owed to this supplier:`
- L388 [jsx-attr:label]: `Against which order`
- L389 [jsx-attr:placeholder]: `Choose an order to pay`
- L393 [prop:label]: `No unpaid order loaded`
- L409 [jsx-text]: `No unpaid received purchase orders are available for this supplier.`
- L414 [jsx-attr:label]: `Transaction reference`
- L435 [jsx-attr:label]: `Payment channel`
- L437 [prop:label]: `Bank transfer`
- L438 [prop:label]: `Cash`
- L439 [prop:label]: `Mobile money`
- L452 [jsx-text]: `Cancel`
- L459 [jsx-text]: `Record payment`

### frontend/src/components/dashboard/InventoryStaffDashboard.tsx (37)
- L78 [jsx-text]: `Warehouse Inventory:`
- L80 [jsx-text]: `Inventory Operations`
- L83 [jsx-text]: `Real-time stock on hand, replenishment advice, out-of-stock items, and AI stockout risk projections.`
- L96 [jsx-text]: `Refresh Stock`
- L106 [jsx-text]: `New Adjustment`
- L119 [jsx-attr:title]: `Catalog Items`
- L121 [hardcoded-locale-format]: `stockStats.totalUnits.toLocaleString`
- L126 [jsx-attr:title]: `Healthy Stock Items`
- L133 [jsx-attr:title]: `Low Stock Items`
- L140 [jsx-attr:title]: `Out of Stock`
- L157 [jsx-text]: `AI Stockout Risk Projections (Next 30 Days)`
- L159 [jsx-text]: `Demand Velocity vs Stock`
- L164 [jsx-text]: `Calculating burn rates...`
- L168 [jsx-text]: `No imminent stockout risks detected`
- L169 [jsx-text]: `Current stock levels cover forecasted 30-day demand.`
- L181 [jsx-text]: `SKU:`
- L181 [jsx-text]: `• On hand:`
- L181 [jsx-text]: `units • Daily burn:`
- L207 [jsx-text]: `Recommended Reorder Quantities`
- L210 [jsx-text]: `Create PO`
- L216 [jsx-text]: `Calculating safety stocks...`
- L220 [jsx-text]: `Inventory is properly balanced`
- L221 [jsx-text]: `All items are above their calculated reorder points.`
- L233 [jsx-text]: `SKU:`
- L233 [jsx-text]: `• Stock:`
- L233 [jsx-text]: `(Reorder point:`
- L238 [jsx-text]: `units`
- L241 [jsx-text]: `Lead:`
- L241 [jsx-text]: `d • Safety:`
- L261 [jsx-text]: `Stock Catalog`
- L262 [jsx-text]: `Browse all SKU balances`
- L275 [jsx-text]: `Adjustments`
- L276 [jsx-text]: `Damaged & recount logging`
- L289 [jsx-text]: `Transfers`
- L290 [jsx-text]: `Inter-warehouse stock`
- L303 [jsx-text]: `Movements Report`
- L304 [jsx-text]: `Audit in/out ledger`

### frontend/src/components/dashboard/SalesOrderTable.tsx (37)
- L112 [jsx-text]: `Search orders`
- L125 [jsx-attr:placeholder]: `Order number or customer`
- L135 [jsx-attr:title]: `Filter from date`
- L136 [jsx-attr:aria-label]: `Filter from date`
- L144 [jsx-attr:title]: `Filter to date`
- L145 [jsx-attr:aria-label]: `Filter to date`
- L154 [jsx-text]: `Reset`
- L160 [jsx-text]: `Filter by order status`
- L168 [jsx-text]: `All statuses`
- L169 [jsx-text]: `Paid`
- L170 [jsx-text]: `Pending`
- L171 [jsx-text]: `Cancelled`
- L174 [jsx-text]: `Filter by payment status`
- L182 [jsx-text]: `All payments`
- L183 [jsx-text]: `Paid`
- L184 [jsx-text]: `Unpaid`
- L190 [jsx-attr:aria-label]: `Refresh orders`
- L210 [jsx-text]: `Loading orders`
- L219 [jsx-text]: `Orders could not be loaded`
- L225 [jsx-text]: `Try again`
- L233 [jsx-attr:title]: `No orders match`
- L249 [jsx-text]: `Sales orders you are authorised to see, newest first`
- L253 [jsx-text]: `Order`
- L254 [jsx-text]: `Date`
- L255 [jsx-text]: `Customer`
- L256 [jsx-text]: `Cashier`
- L257 [jsx-text]: `Items`
- L258 [jsx-text]: `Total`
- L259 [jsx-text]: `Payment`
- L260 [jsx-text]: `Status`
- L326 [jsx-text]: `of`
- L335 [jsx-attr:aria-label]: `Previous page of orders`
- L341 [jsx-text]: `Page`
- L341 [jsx-text]: `of`
- L347 [jsx-attr:aria-label]: `Next page of orders`
- L380 [jsx-text]: `Cancelled`
- L384 [jsx-text]: `Paid`

### frontend/src/app/(dashboard)/tax/rules/page.tsx (35)
- L83 [jsx-attr:title]: `Tax Rules & Classifications`
- L84 [jsx-attr:subtitle]: `Rules are effective-dated. Verify source, taxpayer applicability, and exemptions before setting a rule to VERIFIED. Payroll finalisation req`
- L88 [jsx-text]: `Cancel`
- L88 [jsx-text]: `Add Rule`
- L98 [jsx-text]: `New Effective-Dated Rule`
- L100 [jsx-text]: `Always cite a statutory source and set verification status to Accountant Review Required unless the rule has been legally verified.`
- L112 [jsx-attr:placeholder]: `Rule code (e.g. VAT_STANDARD)`
- L114 [jsx-attr:placeholder]: `Rule name`
- L122 [jsx-attr:placeholder]: `Rate e.g. 0.15 for 15%`
- L127 [jsx-attr:placeholder]: `Effective to (optional)`
- L131 [prop:label]: `Accountant review required`
- L132 [prop:label]: `Verified`
- L138 [jsx-attr:placeholder]: `Statutory source URL`
- L142 [jsx-attr:placeholder]: `Notes / bracket details (e.g. upperBound=4000)`
- L149 [jsx-text]: `Cancel`
- L161 [jsx-text]: `Active Tax Rules`
- L163 [jsx-text]: `rule`
- L169 [jsx-text]: `Loading rules…`
- L173 [jsx-text]: `Unable to load rules. Start the backend to fetch live data.`
- L176 [jsx-text]: `No active tax rules. The backend seeds Ethiopian defaults on first startup.`
- L182 [jsx-text]: `Rule`
- L183 [jsx-text]: `Type`
- L184 [jsx-text]: `Rate`
- L185 [jsx-text]: `Effective period`
- L186 [jsx-text]: `Status`
- L187 [jsx-text]: `Source`
- L188 [jsx-text]: `Actions`
- L220 [jsx-text]: `Source`
- L234 [jsx-text]: `Verify`
- L250 [jsx-text]: `Important:`
- L250 [jsx-text]: `All rules are seeded with`
- L250 [jsx-text]: `Accountant Review Required`
- L250 [jsx-text]: `status. An authorised accountant must set each rule to`
- L251 [jsx-text]: `Verified`
- L251 [jsx-text]: `before payroll can be finalised. Do not verify a rule without checking the statutory source.`

### frontend/src/app/(dashboard)/accountant/tax-compliance/page.tsx (34)
- L68 [jsx-text]: `Access Restricted`
- L69 [jsx-text]: `You need TAX_DASHBOARD_VIEW or ACCOUNTING_VIEW permission to access this page.`
- L85 [jsx-attr:title]: `Tax & Compliance Hub`
- L86 [jsx-attr:subtitle]: `Ethiopian VAT, Turnover Tax, Withholding, and Statutory Compliance Deadlines`
- L102 [jsx-text]: `Refresh`
- L118 [jsx-text]: `Output VAT (Sales)`
- L122 [jsx-text]: `Standard 15% rate applied to sales`
- L127 [jsx-text]: `Input VAT Recoverable`
- L131 [jsx-text]: `Verified purchases with tax invoices`
- L136 [jsx-text]: `Net VAT Liability`
- L149 [jsx-text]: `Compliance Health Score`
- L155 [jsx-text]: `pending compliance action(s)`
- L166 [jsx-text]: `Tax Management`
- L170 [jsx-text]: `Log tax payments, file returns, calculate monthly VAT declarations, and view tax settlement history.`
- L173 [jsx-text]: `Open Tax Manager`
- L182 [jsx-text]: `Monthly Tax Reports`
- L186 [jsx-text]: `Generate monthly and annual VAT, TOT, and withholding tax summaries with drilldowns to individual invoices.`
- L189 [jsx-text]: `View Tax Reports`
- L198 [jsx-text]: `Tax Rules & Rates`
- L202 [jsx-text]: `Configure ERCA standard VAT (15%), TOT rates (2%/10%), withholding exemptions, and category taxability.`
- L205 [jsx-text]: `Manage Rules`
- L214 [jsx-text]: `AI Compliance Center`
- L218 [jsx-text]: `Audit logs, automated compliance health checks, statutory filing checklists, and conversational AI audit analysis.`
- L221 [jsx-text]: `Open Compliance`
- L230 [jsx-text]: `Ethiopian Revenue and Customs Authority (ERCA) Filing Deadlines`
- L234 [jsx-text]: `Value Added Tax (VAT)`
- L235 [jsx-text]: `30th of Every Month`
- L237 [jsx-text]: `Proclamation No. 285/2002. Reconcile sales invoices with purchase input VAT declarations.`
- L241 [jsx-text]: `Employment Income Tax & Pension`
- L242 [jsx-text]: `30th of Every Month`
- L244 [jsx-text]: `Proclamations No. 979/2016 and 715/2011. Pay withholding and 7% + 11% pension contributions.`
- L248 [jsx-text]: `Annual Business Profit Tax`
- L249 [jsx-text]: `Hamle 30 (August 6) / Sene 30`
- L251 [jsx-text]: `Category A & B taxpayers annual audited accounts filing based on Ethiopian fiscal year.`

### frontend/src/components/dashboard/SupervisorDashboard.tsx (34)
- L163 [jsx-text]: `Floor Operations:`
- L165 [jsx-text]: `Branch Supervisor View`
- L168 [jsx-text]: `Branch:`
- L173 [jsx-text]: `Cashier floor monitoring, pending void/refund sign-offs, and store alerts for today (`
- L193 [jsx-text]: `Refresh Floor`
- L205 [jsx-attr:title]: `Today Floor Sales`
- L212 [jsx-attr:title]: `Amount Collected`
- L223 [jsx-attr:title]: `Discounts & Returns`
- L230 [jsx-attr:title]: `Pending Approvals`
- L246 [jsx-text]: `Pending Void & Refund Authorization Queue (`
- L252 [jsx-text]: `Full Approvals Page`
- L258 [jsx-text]: `Checking pending requests...`
- L262 [jsx-text]: `Approval queue is clear`
- L263 [jsx-text]: `All cashier void and refund requests have been resolved.`
- L270 [jsx-text]: `Order`
- L271 [jsx-text]: `Type`
- L272 [jsx-text]: `Amount`
- L273 [jsx-text]: `Reason`
- L274 [jsx-text]: `Actions`
- L317 [jsx-text]: `Approve`
- L326 [jsx-text]: `Reject`
- L346 [jsx-text]: `Floor Sales Hourly Activity`
- L371 [jsx-text]: `Floor Stock Warnings (`
- L374 [jsx-text]: `View Inventory`
- L380 [jsx-text]: `Checking product levels...`
- L382 [jsx-text]: `All product stock levels are healthy.`
- L392 [jsx-text]: `SKU:`
- L394 [jsx-text]: `Out of Stock`
- L405 [jsx-text]: `SKU:`
- L405 [jsx-text]: `• Stock:`
- L405 [jsx-text]: `(Reorder:`
- L408 [jsx-text]: `Low Stock`
- L425 [jsx-text]: `Supervisor Operational Briefing`
- L442 [jsx-attr:title]: `Floor Sales Orders Today`

### frontend/src/app/(dashboard)/payroll/profiles/page.tsx (32)
- L94 [jsx-attr:title]: `Employee Payroll Profiles`
- L95 [jsx-attr:subtitle]: `Salary and tax-profile information is restricted to authorised payroll staff. A profile must be active for the employee to be included in a `
- L99 [jsx-text]: `Add Profile`
- L107 [jsx-text]: `Active Payroll Profiles`
- L111 [jsx-text]: `Loading profiles…`
- L115 [jsx-text]: `Unable to load profiles. Backend may be unavailable.`
- L119 [jsx-text]: `No payroll profiles configured yet.`
- L122 [jsx-text]: `Add first profile`
- L131 [jsx-text]: `Employee`
- L132 [jsx-text]: `Department`
- L133 [jsx-text]: `Job title`
- L134 [jsx-text]: `Basic salary`
- L135 [jsx-text]: `Pension eligible`
- L136 [jsx-text]: `Effective from`
- L137 [jsx-text]: `Status`
- L179 [jsx-attr:title]: `Add Payroll Profile`
- L182 [jsx-text]: `Select a staff member and enter their gross basic salary. Ethiopian employment income tax and pension contributions will be calculated autom`
- L188 [jsx-text]: `Staff member`
- L196 [jsx-text]: `— Select employee —`
- L204 [jsx-text]: `Loading staff list…`
- L211 [jsx-text]: `Basic salary (ETB/month)`
- L217 [jsx-attr:placeholder]: `e.g. 15000.00`
- L224 [jsx-text]: `Effective from`
- L236 [jsx-text]: `Bank account (masked, optional)`
- L239 [jsx-attr:placeholder]: `e.g. **** **** 4521`
- L252 [jsx-text]: `Eligible for pension contribution (7% employee + 11% employer)`
- L257 [jsx-text]: `Estimated deductions (indicative)`
- L259 [jsx-text]: `Gross salary:`
- L261 [jsx-text]: `Employee pension (7%):`
- L263 [jsx-text]: `Employer pension (11%):`
- L266 [jsx-text]: `Exact income tax is calculated progressively on payroll creation using verified rules.`
- L278 [jsx-text]: `Cancel`

### frontend/src/app/(dashboard)/accountant/profit-loss/page.tsx (31)
- L61 [jsx-text]: `You do not have permission to view Profit &amp; Loss statements.`
- L67 [prop:name]: `Net Sales`
- L68 [prop:name]: `COGS`
- L69 [prop:name]: `Gross Profit`
- L70 [prop:name]: `Operating Exp`
- L71 [prop:name]: `Payroll Exp`
- L72 [prop:name]: `Net Profit`
- L78 [jsx-attr:title]: `Profit &amp; Loss Statement`
- L79 [jsx-attr:subtitle]: `Accrual basis statement of comprehensive income and operational profitability`
- L89 [jsx-text]: `to`
- L118 [jsx-text]: `Export CSV`
- L127 [jsx-text]: `Refresh`
- L142 [jsx-attr:label]: `Gross Sales`
- L143 [jsx-attr:label]: `Net Sales`
- L144 [jsx-attr:label]: `Cost of Goods Sold`
- L145 [jsx-attr:label]: `Gross Profit`
- L146 [jsx-attr:label]: `Total Operating Expenses`
- L147 [jsx-attr:label]: `Net Profit`
- L154 [jsx-text]: `Income &amp; Expense Distribution`
- L172 [jsx-text]: `Statement of Comprehensive Income —`
- L172 [jsx-text]: `to`
- L180 [jsx-text]: `1. Operating Revenue`
- L182 [jsx-text]: `Merchandise Sales Revenue`
- L186 [jsx-text]: `Less: Sales Returns &amp; Discounts`
- L190 [jsx-text]: `Net Sales Revenue`
- L197 [jsx-text]: `2. Cost of Sales`
- L199 [jsx-text]: `Cost of Goods Sold (Inventory Outflows)`
- L203 [jsx-text]: `Gross Profit (Gross Margin:`
- L210 [jsx-text]: `3. Operating Expenses`
- L218 [jsx-text]: `Total Operating Expenses`
- L226 [jsx-text]: `Net Profit / (Loss) for Period`

### frontend/src/app/(dashboard)/approvals/page.tsx (31)
- L110 [jsx-attr:title]: `Approvals Center`
- L111 [jsx-attr:subtitle]: `Cross-module pending approvals, maker-checker enforcement, and escalation history`
- L115 [jsx-attr:aria-label]: `Filter by entity type`
- L120 [jsx-text]: `All Entity Types`
- L121 [jsx-text]: `Purchase Orders`
- L122 [jsx-text]: `Returns`
- L123 [jsx-text]: `Expenses`
- L124 [jsx-text]: `Stock Adjustments`
- L125 [jsx-text]: `Sale Voids`
- L126 [jsx-text]: `Sale Refunds`
- L129 [jsx-text]: `Refresh`
- L138 [jsx-text]: `Pending Queue (`
- L143 [jsx-text]: `Loading approval queue...`
- L145 [jsx-text]: `No pending approval requests.`
- L151 [jsx-text]: `Type`
- L152 [jsx-text]: `Reference`
- L153 [jsx-text]: `Amount`
- L154 [jsx-text]: `Requested By`
- L155 [jsx-text]: `Status`
- L156 [jsx-text]: `Requested`
- L157 [jsx-text]: `Actions`
- L185 [jsx-text]: `Approve`
- L193 [jsx-text]: `Reject`
- L202 [jsx-text]: `Escalate`
- L210 [jsx-text]: `History`
- L227 [jsx-text]: `Approval Trail #`
- L230 [jsx-text]: `Close`
- L255 [jsx-text]: `Approval Policies`
- L268 [jsx-text]: `Permission:`
- L268 [jsx-text]: `| Levels:`
- L281 [jsx-text]: `Toggle`

### frontend/src/app/(dashboard)/sales/new/page.tsx (30)
- L441 [jsx-text]: `Back to Sales`
- L447 [jsx-attr:title]: `New Sale`
- L448 [jsx-attr:subtitle]: `Create a sale, validate stock and automatically reduce inventory.`
- L458 [jsx-text]: `Tax and selling context could not be loaded.`
- L460 [jsx-text]: `Retry`
- L468 [jsx-attr:label]: `Customer`
- L480 [jsx-attr:label]: `Warehouse`
- L495 [jsx-attr:label]: `Payment Method`
- L499 [prop:label]: `Cash`
- L503 [prop:label]: `Bank Transfer`
- L507 [prop:label]: `Card`
- L511 [prop:label]: `Mobile Money`
- L525 [jsx-text]: `Products`
- L536 [jsx-text]: `Add Product`
- L544 [jsx-text]: `Product`
- L546 [jsx-text]: `Available`
- L548 [jsx-text]: `Quantity`
- L550 [jsx-text]: `Unit Price`
- L552 [jsx-text]: `Subtotal`
- L554 [jsx-text]: `Action`
- L654 [jsx-attr:label]: `Payment Status`
- L658 [prop:label]: `Paid`
- L662 [prop:label]: `Unpaid`
- L672 [jsx-attr:label]: `Discount`
- L687 [jsx-text]: `Total Products`
- L693 [jsx-text]: `Total Units`
- L699 [jsx-text]: `Subtotal`
- L705 [jsx-text]: `Discount`
- L717 [jsx-text]: `Final Total`
- L734 [jsx-text]: `Cancel`

### frontend/src/app/(dashboard)/sales/[id]/page.tsx (30)
- L68 [jsx-text]: `Loading order details...`
- L77 [jsx-text]: `Back`
- L81 [jsx-text]: `Order could not be found or loaded`
- L88 [jsx-text]: `Try again`
- L90 [jsx-text]: `Go to Sales`
- L105 [jsx-attr:label]: `Order Details`
- L110 [jsx-text]: `Back`
- L115 [jsx-text]: `Order`
- L118 [jsx-text]: `Created at`
- L124 [jsx-text]: `Status:`
- L127 [jsx-text]: `Payment:`
- L140 [jsx-text]: `Customer`
- L154 [jsx-text]: `Cashier & Branch`
- L172 [jsx-text]: `Payment Method`
- L177 [jsx-text]: `Paid:`
- L189 [jsx-text]: `Net Final Total`
- L204 [jsx-text]: `Pay with Chapa`
- L229 [jsx-text]: `Order Items (`
- L234 [jsx-text]: `No items recorded on this order.`
- L240 [jsx-text]: `Product`
- L242 [jsx-text]: `Quantity`
- L243 [jsx-text]: `Unit Price`
- L244 [jsx-text]: `Discount`
- L245 [jsx-text]: `Line Total`
- L283 [jsx-text]: `Gross Subtotal:`
- L288 [jsx-text]: `Discount:`
- L294 [jsx-text]: `Tax:`
- L299 [jsx-text]: `Final Total:`
- L303 [jsx-text]: `Amount Collected:`
- L308 [jsx-text]: `Outstanding Balance:`

### frontend/src/components/chat/ChatbotWidget.tsx (30)
- L148 [jsx-attr:title]: `Open full page`
- L149 [jsx-attr:aria-label]: `Open full chatbot page`
- L158 [jsx-attr:aria-label]: `Close chatbot`
- L171 [jsx-text]: `Checking your role…`
- L385 [jsx-attr:aria-label]: `Toggle conversation history`
- L388 [jsx-text]: `History`
- L395 [jsx-text]: `New`
- L402 [jsx-attr:aria-label]: `Recent conversations`
- L407 [jsx-text]: `No conversations yet. Ask a question to start one.`
- L668 [jsx-text]: `Verify your order using the email and order number on your receipt to ask about products, orders, returns, and payments.`
- L678 [jsx-text]: `Email address`
- L697 [jsx-text]: `Order number`
- L704 [jsx-attr:placeholder]: `SO-000123`
- L738 [jsx-text]: `Back to role view`
- L746 [jsx-text]: `Staff sign in`
- L749 [jsx-text]: `Public customer support`
- L757 [jsx-text]: `Open full support page`
- L778 [jsx-text]: `Role view`
- L793 [jsx-text]: `New`
- L798 [jsx-attr:title]: `Sign out of support chat`
- L799 [jsx-attr:aria-label]: `Sign out of support chat`
- L809 [jsx-attr:aria-label]: `Your conversations`
- L814 [jsx-text]: `No conversations yet.`
- L861 [jsx-attr:placeholder]: `Ask about a product or your order…`
- L899 [jsx-text]: `Staff AI Assistant is not enabled for`
- L902 [jsx-text]: `This role does not hold the`
- L902 [jsx-text]: `AI_ASSISTANT_USE`
- L903 [jsx-text]: `permission. Ask a Super Admin or Manager if you need access.`
- L912 [jsx-text]: `Quick shortcuts for your role`
- L937 [jsx-text]: `Open Customer Support Chat`

### frontend/src/app/(dashboard)/finance/receivables/page.tsx (29)
- L212 [prop:label]: `Customer`
- L219 [prop:label]: `Invoices`
- L222 [prop:label]: `Invoiced`
- L225 [prop:label]: `Paid`
- L228 [prop:label]: `Outstanding`
- L237 [prop:label]: `Oldest`
- L242 [prop:label]: `Ageing`
- L263 [jsx-attr:title]: `Receivables`
- L264 [jsx-attr:subtitle]: `Every outstanding invoice, computed server-side from the sales ledger`
- L269 [jsx-text]: `Balances as at`
- L282 [jsx-attr:title]: `Total Outstanding`
- L289 [jsx-attr:title]: `Overdue`
- L296 [jsx-attr:title]: `Customers Owing`
- L303 [jsx-attr:title]: `Collection Rate`
- L331 [jsx-text]: `Record payment`
- L339 [jsx-text]: `Nobody owes anything as at`
- L339 [jsx-text]: `. That is an empty answer, not a missing one — every outstanding invoice was walked, not just those on the first page of a list.`
- L354 [jsx-text]: `Total outstanding:`
- L362 [jsx-attr:label]: `Against which invoice`
- L363 [jsx-attr:placeholder]: `Choose an invoice to settle`
- L367 [prop:label]: `No unpaid invoice loaded`
- L388 [jsx-text]: `The unpaid invoices for this customer are not on the pages of the sales list that have loaded. Open the sale order from the sales screen to `
- L395 [jsx-attr:label]: `Payment reference / receipt number`
- L416 [jsx-attr:label]: `Payment channel`
- L418 [prop:label]: `Cash in register`
- L419 [prop:label]: `Bank transfer`
- L420 [prop:label]: `Mobile money`
- L437 [jsx-text]: `Cancel`
- L444 [jsx-text]: `Record payment`

### frontend/src/app/(dashboard)/sales/page.tsx (24)
- L70 [prop:label]: `Reference`
- L71 [prop:label]: `Customer`
- L74 [prop:label]: `Cashier`
- L85 [prop:label]: `Branch`
- L95 [prop:label]: `Date`
- L96 [prop:label]: `Total`
- L97 [prop:label]: `Paid`
- L98 [prop:label]: `Payment`
- L99 [prop:label]: `Status`
- L105 [jsx-attr:label]: `Sales`
- L108 [jsx-attr:title]: `Sales`
- L112 [jsx-text]: `New Sale`
- L125 [jsx-attr:title]: `View order`
- L134 [jsx-attr:title]: `Open order page`
- L150 [jsx-text]: `Customer`
- L151 [jsx-text]: `Date`
- L153 [jsx-text]: `Cashier`
- L157 [jsx-text]: `Branch`
- L161 [jsx-text]: `Warehouse`
- L164 [jsx-text]: `Status`
- L165 [jsx-text]: `Payment`
- L188 [jsx-text]: `Subtotal:`
- L189 [jsx-text]: `Discount:`
- L190 [jsx-text]: `Total:`

### frontend/src/app/(dashboard)/settings/page.tsx (24)
- L144 [jsx-attr:subtitle]: `Display preferences (local only — no settings API)`
- L154 [jsx-text]: `Business Profile`
- L156 [jsx-text]: `Company name defaults from`
- L156 [jsx-text]: `NEXT_PUBLIC_APP_NAME`
- L156 [jsx-text]: `. Changes are saved to localStorage for display on this device — they are not written to the database.`
- L164 [jsx-attr:label]: `Company Name`
- L170 [jsx-attr:label]: `Tax ID / TIN`
- L174 [jsx-attr:placeholder]: `Optional`
- L178 [jsx-attr:label]: `Address`
- L182 [jsx-attr:placeholder]: `Optional`
- L186 [jsx-attr:label]: `Phone`
- L190 [jsx-attr:placeholder]: `Optional`
- L193 [jsx-attr:label]: `Email`
- L198 [jsx-attr:placeholder]: `Optional`
- L202 [jsx-text]: `Save to this browser`
- L203 [jsx-text]: `Not persisted to the server`
- L213 [jsx-text]: `Branches &amp; POS Default Selling Warehouse`
- L216 [jsx-text]: `Configure which active warehouse fulfills POS sales for each branch. Staff assigned to a branch automatically sell from its configured defau`
- L222 [jsx-text]: `No branches configured.`
- L267 [jsx-attr:label]: `Default Selling Warehouse`
- L293 [jsx-text]: `Organization Security &amp; Maker-Checker`
- L296 [jsx-text]: `When Strict Maker-Checker is enabled, even Super Admins cannot self-approve financial or operational submissions they created.`
- L304 [jsx-text]: `Strict Maker-Checker Enforcement`
- L307 [jsx-text]: `Current status:`

### frontend/src/app/(dashboard)/accountant/credit-notes/page.tsx (23)
- L68 [jsx-attr:title]: `AR / AP Aging & Credit Notes`
- L68 [jsx-attr:subtitle]: `Subledger aging buckets (0-30, 31-60, 61-90, 90+ days) and GL-integrated credit notes`
- L71 [jsx-attr:title]: `Accounts Receivable Aging`
- L72 [jsx-attr:title]: `Accounts Payable Aging`
- L76 [jsx-text]: `Issue Customer / Supplier Credit Note`
- L80 [jsx-attr:label]: `Note Type`
- L84 [prop:label]: `Customer Credit Note`
- L85 [prop:label]: `Supplier Credit Note`
- L89 [jsx-attr:label]: `Amount (ETB)`
- L90 [jsx-attr:label]: `Reason`
- L91 [jsx-text]: `Issue Credit Note`
- L97 [jsx-text]: `Credit Notes (`
- L100 [jsx-text]: `No credit notes issued yet.`
- L105 [jsx-text]: `Number`
- L105 [jsx-text]: `Type`
- L105 [jsx-text]: `Partner`
- L105 [jsx-text]: `Amount`
- L105 [jsx-text]: `Applied`
- L105 [jsx-text]: `Status`
- L133 [jsx-text]: `Total Outstanding:`
- L137 [jsx-text]: `No open balances.`
- L143 [jsx-text]: `Partner`
- L143 [jsx-text]: `Total`

### frontend/src/app/(dashboard)/accountant/periods/page.tsx (22)
- L80 [prop:description]: `Opening debit`
- L81 [prop:description]: `Opening credit`
- L98 [jsx-attr:title]: `Fiscal Periods & Opening Balances`
- L99 [jsx-attr:subtitle]: `Manage open/closed monthly periods and post verified opening GL balances`
- L110 [jsx-text]: `Close`
- L119 [jsx-text]: `Fiscal Periods`
- L123 [jsx-text]: `Loading fiscal periods...`
- L129 [jsx-text]: `Period`
- L130 [jsx-text]: `Window`
- L131 [jsx-text]: `Status`
- L132 [jsx-text]: `Closed / Reopened`
- L133 [jsx-text]: `Notes`
- L134 [jsx-text]: `Actions`
- L141 [jsx-text]: `to`
- L153 [jsx-text]: `Reopen`
- L157 [jsx-text]: `Close Period`
- L174 [jsx-text]: `Post Balanced Opening Balances`
- L178 [jsx-attr:label]: `Effective Date`
- L179 [jsx-attr:label]: `Debit Account Code`
- L180 [jsx-attr:label]: `Credit Account Code`
- L181 [jsx-attr:label]: `Amount (ETB)`
- L182 [jsx-text]: `Post Opening Entry`

### frontend/src/app/(dashboard)/finance/expenses/page.tsx (22)
- L97 [prop:label]: `Date`
- L100 [prop:label]: `Category`
- L101 [prop:label]: `Description`
- L102 [prop:label]: `Recorded By`
- L105 [prop:label]: `Status`
- L108 [prop:label]: `Amount`
- L116 [jsx-attr:title]: `Expenses`
- L119 [jsx-text]: `Record Expense`
- L136 [jsx-attr:title]: `Approve expense`
- L137 [jsx-attr:aria-label]: `Approve expense`
- L146 [jsx-attr:title]: `Reject expense`
- L147 [jsx-attr:aria-label]: `Reject expense`
- L159 [jsx-attr:title]: `Delete expense`
- L160 [jsx-attr:aria-label]: `Delete expense`
- L172 [jsx-attr:title]: `Record Expense`
- L174 [jsx-attr:label]: `Category`
- L175 [jsx-attr:label]: `Description`
- L176 [jsx-attr:label]: `Amount (ETB)`
- L177 [jsx-attr:label]: `Expense Date`
- L179 [jsx-text]: `Cancel`
- L180 [jsx-text]: `Save`
- L184 [jsx-attr:title]: `Delete Expense`

### frontend/src/app/(public)/support/page.tsx (22)
- L245 [jsx-text]: `StockFlow Support`
- L248 [jsx-text]: `Ask about products, your orders, returns and payments.`
- L258 [jsx-text]: `Sign in with the email and order number on your receipt. No password is needed or stored.`
- L266 [jsx-text]: `Email address`
- L283 [jsx-text]: `Order number`
- L290 [jsx-attr:placeholder]: `SO-000123`
- L312 [jsx-text]: `The token this creates works for this conversation and expires. It is never used for anything else.`
- L318 [jsx-text]: `Are you a member of staff?`
- L320 [jsx-text]: `Sign in to the dashboard`
- L335 [jsx-text]: `StockFlow Support`
- L338 [jsx-text]: `Signed in as`
- L343 [jsx-text]: `Verified order`
- L349 [jsx-text]: `Sign out`
- L362 [jsx-text]: `New chat`
- L367 [jsx-attr:aria-label]: `Open conversation list`
- L370 [jsx-text]: `History (`
- L374 [jsx-text]: `Read-only · cannot place orders or issue refunds`
- L381 [jsx-attr:aria-label]: `Your conversations`
- L385 [jsx-text]: `No conversations yet. Ask a question to start one.`
- L415 [jsx-attr:aria-label]: `Assistant`
- L419 [jsx-text]: `I can answer from the product catalogue and your own orders. I cannot see other customers, and I cannot take an order — for that, ask a memb`
- L432 [jsx-attr:placeholder]: `Ask about a product or your order…`

### frontend/src/app/(dashboard)/accountant/ledger/page.tsx (20)
- L60 [jsx-text]: `You do not have permission to view the General Ledger.`
- L68 [jsx-attr:title]: `General Ledger`
- L69 [jsx-attr:subtitle]: `Individual account transaction activity and running balance trail`
- L78 [jsx-text]: `Refresh`
- L94 [jsx-text]: `Select Account`
- L109 [jsx-text]: `From Date`
- L119 [jsx-text]: `To Date`
- L143 [jsx-text]: `Export CSV`
- L152 [jsx-text]: `Opening Balance`
- L156 [jsx-text]: `Period Debits`
- L160 [jsx-text]: `Period Credits`
- L164 [jsx-text]: `Closing Balance`
- L175 [jsx-text]: `Date`
- L176 [jsx-text]: `Entry #`
- L177 [jsx-text]: `Reference`
- L178 [jsx-text]: `Description`
- L179 [jsx-text]: `Debit (ETB)`
- L180 [jsx-text]: `Credit (ETB)`
- L181 [jsx-text]: `Running Balance (ETB)`
- L195 [jsx-text]: `No transactions recorded for this account in the selected period.`

### frontend/src/app/(dashboard)/finance/profit-loss/page.tsx (20)
- L61 [jsx-attr:title]: `Profit & Loss`
- L82 [jsx-text]: `Try again`
- L93 [jsx-attr:title]: `Profit & Loss`
- L94 [jsx-attr:subtitle]: `Calculated from validated records: cost of goods frozen at the point of sale, approved expenses only`
- L110 [jsx-attr:title]: `Net Sales`
- L117 [jsx-attr:title]: `Cost of Goods Sold`
- L124 [jsx-attr:title]: `Gross Profit`
- L132 [jsx-attr:title]: `Net Profit`
- L145 [jsx-text]: `Very little trading in this period`
- L147 [jsx-text]: `The arithmetic is correct but rests on too few transactions to mean much; percentages will swing on a single sale.`
- L156 [jsx-text]: `Statement of Operations`
- L208 [jsx-text]: `was`
- L218 [jsx-text]: `Nothing was traded in this period, so there is nothing to report. This is an empty answer, not a missing one.`
- L230 [jsx-text]: `Not part of the result`
- L233 [jsx-text]: `Figures that are easy to mistake for income, profit or liability.`
- L239 [jsx-attr:label]: `Sales tax collected`
- L244 [jsx-attr:label]: `Cash actually received`
- L249 [jsx-attr:label]: `Invoiced but not yet paid`
- L254 [jsx-attr:label]: `Owed by customers`
- L259 [jsx-attr:label]: `Owed to suppliers`

### frontend/src/app/(dashboard)/inventory/transfers/page.tsx (20)
- L230 [prop:label]: `Reference`
- L241 [prop:label]: `Date`
- L248 [prop:label]: `Warehouse`
- L255 [prop:label]: `Product`
- L262 [prop:label]: `Quantity`
- L269 [prop:label]: `Type`
- L280 [prop:label]: `Status`
- L309 [jsx-attr:title]: `Transfers`
- L310 [jsx-attr:subtitle]: `Record stock transfers between warehouses`
- L314 [jsx-text]: `New Transfer`
- L329 [jsx-attr:title]: `New Stock Transfer`
- L341 [jsx-attr:label]: `From Warehouse`
- L343 [jsx-attr:placeholder]: `Select source warehouse`
- L354 [jsx-attr:label]: `To Warehouse`
- L356 [jsx-attr:placeholder]: `Select destination warehouse`
- L367 [jsx-attr:label]: `Product`
- L369 [jsx-attr:placeholder]: `Select product`
- L380 [jsx-attr:label]: `Quantity`
- L400 [jsx-text]: `Cancel`
- L408 [jsx-text]: `Create Transfer`

### frontend/src/app/(dashboard)/purchases/new/page.tsx (20)
- L426 [jsx-text]: `Some setup data couldn't be loaded (suppliers, products, or warehouses). Check your connection and permissions, then refresh the page.`
- L441 [jsx-text]: `Back to Purchases`
- L450 [jsx-attr:title]: `New Purchase Order`
- L451 [jsx-attr:subtitle]: `Create an order for a supplier. Stock is updated only after the goods are received.`
- L470 [jsx-attr:label]: `Supplier / Vendor`
- L484 [jsx-attr:label]: `Destination Warehouse`
- L509 [jsx-attr:label]: `Expected Delivery Date`
- L523 [jsx-text]: `Products`
- L534 [jsx-text]: `Add Product`
- L544 [jsx-text]: `Product`
- L546 [jsx-text]: `Quantity`
- L548 [jsx-text]: `Unit Cost`
- L550 [jsx-text]: `Subtotal`
- L552 [jsx-text]: `Action`
- L563 [jsx-text]: `No products added. Click "Add Product" to add an item.`
- L633 [jsx-attr:title]: `Remove product`
- L652 [jsx-text]: `Total Products`
- L658 [jsx-text]: `Total Units`
- L664 [jsx-text]: `Purchase Total`
- L684 [jsx-text]: `Cancel`

### frontend/src/app/(dashboard)/reports/tax/page.tsx (20)
- L75 [jsx-text]: `You do not have permission to view Tax Reports.`
- L104 [jsx-attr:title]: `Annual & Monthly Tax Report`
- L123 [jsx-text]: `Refresh`
- L147 [jsx-text]: `Annual Totals —`
- L150 [jsx-attr:label]: `Total Sales`
- L151 [jsx-attr:label]: `Taxable Sales`
- L152 [jsx-attr:label]: `Output VAT`
- L153 [jsx-attr:label]: `Input VAT (Recoverable)`
- L155 [jsx-attr:label]: `Net VAT Liability`
- L160 [jsx-attr:label]: `Tax Payments Made`
- L162 [jsx-attr:label]: `Outstanding Liability`
- L172 [jsx-text]: `No tax data recorded for`
- L173 [jsx-text]: `Tax figures will appear here once sales and purchase transactions are recorded and the tax engine has processed them.`
- L183 [jsx-text]: `Monthly VAT Breakdown`
- L205 [jsx-text]: `Monthly Sales &amp; Taxable Sales`
- L228 [jsx-text]: `Monthly Detail Table`
- L246 [jsx-text]: `Export CSV`
- L277 [jsx-text]: `No Data`
- L289 [jsx-text]: `Annual Total`
- L309 [jsx-text]: `All figures calculated from persisted transaction records using backend tax engine. VAT based on Ethiopian Proclamation No. 285/2002 and ame`

### frontend/src/components/reports/ReportScreen.tsx (20)
- L283 [jsx-attr:placeholder]: `Search the rows below`
- L296 [jsx-text]: `Export refused`
- L300 [jsx-text]: `The figures above are unaffected — an export is a download, not the report.`
- L321 [hardcoded-locale-format]: `filteredRows.length.toLocaleString`
- L321 [jsx-text]: `row`
- L325 [jsx-text]: `matching “`
- L325 [jsx-text]: `” within the rows fetched for`
- L403 [hardcoded-locale-format]: `Number(value).toLocaleString`
- L418 [jsx-text]: `Page`
- L418 [jsx-text]: `of`
- L427 [jsx-text]: `Previous`
- L435 [jsx-text]: `Next`
- L478 [hardcoded-locale-format]: `Number(value).toLocaleString`
- L517 [jsx-text]: `The search covers the rows fetched for this date range only.`
- L520 [jsx-text]: `No transactions were recorded between`
- L520 [jsx-text]: `and`
- L521 [jsx-text]: `. Widen the date range, or record a transaction — this is an empty answer, not a missing one.`
- L525 [jsx-text]: `Nothing has been recorded yet.`
- L534 [jsx-text]: `Clear the search`
- L573 [jsx-text]: `Try again`

### frontend/src/app/(dashboard)/customers/page.tsx (19)
- L66 [prop:label]: `Name`
- L67 [prop:label]: `Phone`
- L68 [prop:label]: `Type`
- L69 [prop:label]: `Status`
- L74 [jsx-text]: `Access Denied`
- L78 [jsx-attr:title]: `Customers`
- L78 [jsx-attr:subtitle]: `Manage clients`
- L81 [jsx-text]: `New Customer`
- L92 [jsx-attr:title]: `Create New Customer`
- L94 [jsx-attr:label]: `Name`
- L95 [jsx-attr:label]: `Phone`
- L96 [jsx-attr:label]: `Email`
- L97 [jsx-attr:label]: `Address`
- L98 [jsx-attr:label]: `Type`
- L100 [prop:label]: `Retail`
- L101 [prop:label]: `Wholesale`
- L102 [prop:label]: `Business`
- L103 [prop:label]: `Walk-in`
- L107 [jsx-text]: `Cancel`

### frontend/src/app/(dashboard)/inventory/page.tsx (19)
- L24 [prop:label]: `Product`
- L30 [prop:label]: `Category`
- L31 [prop:label]: `Qty On Hand`
- L42 [jsx-text]: `reserved ·`
- L42 [jsx-text]: `available`
- L48 [prop:label]: `Reorder At`
- L49 [prop:label]: `Unit Cost`
- L50 [prop:label]: `Stock Value`
- L51 [prop:label]: `Status`
- L53 [jsx-text]: `Out of Stock`
- L54 [jsx-text]: `Low Stock`
- L55 [jsx-text]: `In Stock`
- L63 [jsx-attr:title]: `Inventory`
- L63 [jsx-attr:subtitle]: `Real-time stock levels and valuation`
- L68 [jsx-attr:title]: `Total SKUs`
- L69 [jsx-attr:title]: `Stock Value`
- L70 [jsx-attr:title]: `Low Stock Items`
- L71 [jsx-attr:title]: `Out of Stock`
- L78 [jsx-text]: `Stock Overview`

### frontend/src/app/(dashboard)/reports/purchases/page.tsx (19)
- L20 [jsx-attr:title]: `Purchases`
- L21 [jsx-attr:subtitle]: `What was ordered against what was received, and what remains unpaid`
- L24 [prop:label]: `Order`
- L25 [prop:label]: `Date`
- L26 [prop:label]: `Supplier`
- L27 [prop:label]: `Status`
- L28 [prop:label]: `Payment`
- L29 [prop:label]: `Ordered`
- L30 [prop:label]: `Paid`
- L31 [prop:label]: `Balance due`
- L32 [prop:label]: `Units ordered`
- L33 [prop:label]: `Units received`
- L34 [prop:label]: `Still to come`
- L35 [prop:label]: `Due`
- L51 [jsx-attr:title]: `Ordered Value`
- L57 [jsx-attr:title]: `Units Received`
- L58 [hardcoded-locale-format]: `received.toLocaleString`
- L67 [jsx-attr:title]: `Balance Due`
- L73 [jsx-attr:title]: `Purchase Orders`

### frontend/src/components/ai/AiInsightPanel.tsx (19)
- L64 [jsx-text]: `Business intelligence`
- L75 [jsx-text]: `Analysing recorded transactions…`
- L86 [jsx-text]: `Business intelligence`
- L91 [jsx-text]: `The analysis could not be produced. The figures on this page come from the same records, so they are unaffected — only the commentary and th`
- L101 [jsx-text]: `Try again`
- L126 [jsx-text]: `Suggested reordering`
- L129 [jsx-text]: `Advice only — nothing has been ordered`
- L148 [jsx-text]: `What the numbers say`
- L152 [jsx-text]: `observation`
- L161 [jsx-attr:title]: `Nothing stands out`
- L180 [jsx-text]: `Worth a look`
- L183 [jsx-text]: `Investigation prompts, not findings`
- L195 [jsx-text]: `more in the AI anomalies report.`
- L251 [jsx-text]: `Open the report`
- L348 [jsx-text]: `in stock`
- L374 [jsx-attr:label]: `Reorder point`
- L375 [jsx-attr:label]: `Safety stock`
- L377 [jsx-attr:label]: `Lead time`
- L381 [jsx-attr:label]: `Variability`

### frontend/src/app/(dashboard)/inventory/adjustments/page.tsx (18)
- L88 [prop:label]: `Product`
- L91 [prop:label]: `Category`
- L92 [prop:label]: `Current Stock`
- L96 [prop:label]: `Reorder At`
- L104 [jsx-attr:title]: `Adjustments`
- L105 [jsx-attr:subtitle]: `Manually adjust stock for losses, damages, or corrections`
- L106 [jsx-text]: `New Adjustment`
- L113 [jsx-attr:title]: `New Stock Adjustment`
- L117 [jsx-attr:label]: `Product`
- L119 [jsx-attr:placeholder]: `Select product`
- L124 [jsx-attr:label]: `Warehouse`
- L126 [jsx-attr:placeholder]: `Select warehouse`
- L131 [jsx-attr:label]: `Quantity (positive = add, negative = remove)`
- L133 [jsx-attr:placeholder]: `e.g. -5 for loss, +10 for found`
- L138 [jsx-attr:label]: `Reason / Note`
- L139 [jsx-attr:placeholder]: `e.g. Damaged goods, inventory count correction...`
- L150 [jsx-text]: `Cancel`
- L152 [jsx-text]: `Apply Adjustment`

### frontend/src/app/(dashboard)/reports/inventory-value/page.tsx (18)
- L30 [jsx-text]: `Warehouse`
- L36 [jsx-text]: `All warehouses`
- L49 [jsx-attr:title]: `Inventory Valuation`
- L50 [jsx-attr:subtitle]: `Stock on hand at moving weighted-average cost, per warehouse`
- L57 [prop:label]: `Product`
- L58 [prop:label]: `Warehouse`
- L59 [prop:label]: `On hand`
- L60 [prop:label]: `Unit cost`
- L61 [prop:label]: `Value at cost`
- L62 [prop:label]: `List price`
- L63 [prop:label]: `Value at retail`
- L64 [prop:label]: `Potential margin`
- L78 [jsx-attr:title]: `Stock at Cost`
- L84 [jsx-attr:title]: `Units on Hand`
- L85 [hardcoded-locale-format]: `units.toLocaleString`
- L90 [jsx-attr:title]: `Value at Retail`
- L96 [jsx-attr:title]: `Gross Margin on Hand`
- L104 [jsx-text]: `Costing method:`

### frontend/src/app/(dashboard)/reports/payroll/page.tsx (18)
- L69 [jsx-text]: `You do not have permission to view Payroll Reports.`
- L102 [jsx-attr:title]: `Monthly Payroll Report`
- L103 [jsx-attr:subtitle]: `Gross, net, income tax, pension, and deductions — from finalized payroll periods`
- L119 [jsx-text]: `Refresh`
- L138 [jsx-text]: `No payroll records for`
- L140 [jsx-text]: `Payroll periods will appear here once employee payroll profiles are created and payroll is processed and finalized under Payroll Management.`
- L149 [jsx-text]: `Annual Totals —`
- L152 [jsx-attr:label]: `Gross Payroll`
- L153 [jsx-attr:label]: `Income Tax Withheld`
- L154 [jsx-attr:label]: `Employee Pension`
- L155 [jsx-attr:label]: `Employer Pension`
- L156 [jsx-attr:label]: `Net Payroll`
- L157 [jsx-attr:label]: `Total Employer Cost`
- L163 [jsx-text]: `Payroll Trends`
- L184 [jsx-text]: `Monthly Detail`
- L200 [jsx-text]: `Export CSV`
- L235 [jsx-text]: `Annual Total`
- L251 [jsx-text]: `All figures from finalized payroll periods. Income tax per Ethiopian Income Tax Proclamation No. 979/2016. Pension per Private Organization `

### frontend/src/app/(dashboard)/reports/sales/page.tsx (18)
- L24 [jsx-attr:title]: `Sales & Gross Profit`
- L25 [jsx-attr:subtitle]: `Revenue, cost of goods and margin per sale, from validated records`
- L35 [prop:label]: `Order`
- L36 [prop:label]: `Date`
- L37 [prop:label]: `Customer`
- L38 [prop:label]: `Warehouse`
- L39 [prop:label]: `Gross`
- L40 [prop:label]: `Discount`
- L41 [prop:label]: `Net sales`
- L42 [prop:label]: `Tax`
- L43 [prop:label]: `Cost`
- L44 [prop:label]: `Gross profit`
- L45 [prop:label]: `Payment`
- L54 [jsx-attr:title]: `Net Sales`
- L60 [jsx-attr:title]: `Cost of Goods Sold`
- L66 [jsx-attr:title]: `Gross Profit`
- L76 [jsx-attr:title]: `Units Sold`
- L77 [hardcoded-locale-format]: `Number(totals.unitsSold ?? 0).toLocaleString`

### frontend/src/app/(dashboard)/categories/page.tsx (17)
- L334 [prop:label]: `Category Name`
- L382 [jsx-text]: `Subcategory of:`
- L394 [prop:label]: `Description`
- L411 [prop:label]: `Subcategories`
- L430 [jsx-text]: `items`
- L446 [prop:label]: `None (Top-level Category)`
- L475 [jsx-attr:title]: `Categories`
- L476 [jsx-attr:subtitle]: `Organize your store inventory hierarchy`
- L488 [jsx-text]: `Refresh`
- L493 [jsx-text]: `Add Category`
- L561 [jsx-attr:label]: `Category Name`
- L562 [jsx-attr:placeholder]: `e.g. Dairy & Eggs`
- L572 [jsx-attr:label]: `Description`
- L573 [jsx-attr:placeholder]: `Brief description of product line`
- L582 [jsx-attr:label]: `Parent Category (Optional for nesting)`
- L606 [jsx-text]: `Cancel`
- L632 [jsx-attr:title]: `Delete Category`

### frontend/src/app/(dashboard)/products/page.tsx (17)
- L198 [jsx-text]: `on hand`
- L249 [jsx-attr:label]: `Product Name`
- L249 [jsx-attr:placeholder]: `e.g. Basmati Rice 25kg`
- L250 [jsx-attr:placeholder]: `e.g. RICE-BAS-25`
- L253 [jsx-attr:label]: `Category`
- L253 [prop:label]: `Select Category`
- L254 [jsx-attr:label]: `Barcode (Optional)`
- L254 [jsx-attr:placeholder]: `Scan barcode`
- L257 [jsx-attr:label]: `Purchase Price (ETB)`
- L258 [jsx-attr:label]: `Selling Price (ETB)`
- L273 [jsx-attr:label]: `Reorder Level`
- L274 [jsx-attr:label]: `Status`
- L274 [prop:label]: `Active`
- L274 [prop:label]: `Inactive`
- L284 [jsx-attr:label]: `Opening Stock Warehouse`
- L286 [prop:label]: `Choose a warehouse…`
- L298 [jsx-text]: `Cancel`

### frontend/src/app/(dashboard)/purchases/page.tsx (17)
- L92 [prop:label]: `Reference`
- L93 [prop:label]: `Supplier`
- L94 [prop:label]: `Date`
- L95 [prop:label]: `Total`
- L96 [prop:label]: `Payment`
- L97 [prop:label]: `Status`
- L105 [jsx-attr:title]: `Purchases`
- L107 [jsx-text]: `New PO`
- L119 [jsx-text]: `Approve`
- L124 [jsx-text]: `Receive`
- L140 [jsx-text]: `Supplier`
- L141 [jsx-text]: `Date`
- L142 [jsx-text]: `Status`
- L143 [jsx-text]: `Payment`
- L163 [jsx-text]: `Total:`
- L168 [jsx-attr:title]: `Cancel Purchase Order`
- L169 [jsx-attr:title]: `Receive Purchase Order`

### frontend/src/app/(dashboard)/accountant/balance-sheet/page.tsx (16)
- L44 [jsx-text]: `You do not have permission to view Balance Sheets.`
- L52 [jsx-attr:title]: `Balance Sheet`
- L53 [jsx-attr:subtitle]: `Statement of financial position — Assets, Liabilities, and Owner's Equity`
- L82 [jsx-text]: `Export CSV`
- L91 [jsx-text]: `Refresh`
- L130 [jsx-text]: `Total Assets`
- L134 [jsx-text]: `Liabilities + Equity`
- L147 [jsx-text]: `Assets`
- L151 [jsx-text]: `Current Assets`
- L164 [jsx-text]: `TOTAL ASSETS`
- L176 [jsx-text]: `Liabilities`
- L180 [jsx-text]: `Current Liabilities`
- L193 [jsx-text]: `Total Liabilities`
- L203 [jsx-text]: `Owner&apos;s Equity`
- L217 [jsx-text]: `Total Equity`
- L224 [jsx-text]: `TOTAL LIABILITIES &amp; EQUITY`

### frontend/src/app/(dashboard)/assistant/page.tsx (16)
- L191 [jsx-text]: `The assistant is not available to your role`
- L194 [jsx-text]: `The AI Assistant needs the AI_ASSISTANT_USE permission. Ask a Super Admin or Manager to grant it to your role.`
- L206 [jsx-text]: `AI Assistant`
- L209 [jsx-text]: `Answers from live records, for`
- L210 [jsx-text]: `. Read-only: it cannot place orders, take payments or move stock.`
- L237 [jsx-text]: `New chat`
- L243 [jsx-attr:aria-label]: `Open conversation list`
- L246 [jsx-text]: `History`
- L257 [jsx-attr:aria-label]: `Your conversations`
- L260 [jsx-text]: `Conversations`
- L264 [jsx-text]: `No conversations yet. Ask a question to start one.`
- L300 [jsx-text]: `What this can answer`
- L316 [jsx-text]: `Read-only`
- L319 [jsx-text]: `Answers cover`
- L319 [jsx-text]: `to`
- L331 [jsx-attr:placeholder]: `Ask about sales, profit, stock, balances…`

### frontend/src/app/(dashboard)/suppliers/page.tsx (16)
- L65 [prop:label]: `Company Name`
- L66 [prop:label]: `Contact`
- L67 [prop:label]: `Phone`
- L68 [prop:label]: `Status`
- L73 [jsx-text]: `Access Denied`
- L77 [jsx-attr:title]: `Suppliers`
- L77 [jsx-attr:subtitle]: `Manage vendors`
- L80 [jsx-text]: `New Supplier`
- L91 [jsx-attr:title]: `Create New Supplier`
- L93 [jsx-attr:label]: `Company Name`
- L94 [jsx-attr:label]: `Contact Person`
- L95 [jsx-attr:label]: `Phone`
- L96 [jsx-attr:label]: `Email`
- L97 [jsx-attr:label]: `Address`
- L98 [jsx-attr:label]: `Tax Number`
- L100 [jsx-text]: `Cancel`

### frontend/src/app/(dashboard)/warehouses/page.tsx (16)
- L241 [prop:label]: `Warehouse / Store`
- L258 [prop:label]: `Location`
- L284 [prop:label]: `Supervisor`
- L319 [prop:label]: `Status`
- L336 [jsx-attr:title]: `Warehouses`
- L337 [jsx-attr:subtitle]: `Manage physical depots, branches, retail store fronts, and inventory locations`
- L341 [jsx-text]: `Add Warehouse`
- L366 [jsx-attr:title]: `Edit warehouse`
- L381 [jsx-attr:label]: `Name`
- L382 [jsx-attr:placeholder]: `e.g. Main Distribution Center`
- L389 [jsx-attr:label]: `Location`
- L390 [jsx-attr:placeholder]: `Address or City`
- L397 [jsx-attr:label]: `Manager Name`
- L398 [jsx-attr:placeholder]: `Contact person`
- L404 [jsx-attr:label]: `Phone Number`
- L418 [jsx-text]: `Cancel`

### frontend/src/components/ai/AssistantPanel.tsx (16)
- L109 [jsx-text]: `Ask about the business`
- L111 [jsx-text]: `Read-only`
- L117 [jsx-text]: `Answers are computed from your recorded transactions and always state the period they cover. This assistant cannot change stock, approve a p`
- L131 [jsx-text]: `Ask a question and the answer will show the figures it used.`
- L135 [jsx-text]: `Your dashboard filter (`
- L135 [jsx-text]: `to`
- L135 [jsx-text]: `) will be applied unless the question names a different period.`
- L155 [jsx-text]: `Looking…`
- L162 [jsx-text]: `That question could not be answered.`
- L165 [jsx-text]: `If you do not have permission for this information, ask a manager.`
- L197 [jsx-text]: `Ask a question about the business`
- L203 [jsx-attr:placeholder]: `Ask about sales, profit, stock or balances…`
- L210 [jsx-attr:aria-label]: `Send question`
- L220 [jsx-text]: `What this can answer`
- L275 [jsx-text]: `Verify:`
- L292 [jsx-text]: `What these figures assume`

### frontend/src/app/(dashboard)/accountant/cash-flow/page.tsx (15)
- L45 [jsx-attr:title]: `Cash Flow Statement`
- L46 [jsx-attr:subtitle]: `GL-backed Operating, Investing, and Financing cash movements`
- L51 [jsx-text]: `Refresh`
- L59 [jsx-attr:title]: `Opening Cash & Bank`
- L60 [jsx-attr:title]: `Operating Cash Flow`
- L61 [jsx-attr:title]: `Investing & Financing`
- L62 [jsx-attr:title]: `Closing Cash & Bank`
- L68 [jsx-text]: `Cash Movements (`
- L74 [jsx-text]: `Loading cash flow lines...`
- L76 [jsx-text]: `No posted cash/bank movements in the selected range.`
- L82 [jsx-text]: `Date`
- L83 [jsx-text]: `Section`
- L84 [jsx-text]: `Reference`
- L85 [jsx-text]: `Description`
- L86 [jsx-text]: `Net Cash Impact`

### frontend/src/app/(dashboard)/reports/ai/page.tsx (15)
- L48 [jsx-attr:title]: `Forecast & AI Alerts`
- L49 [jsx-attr:subtitle]: `Computed from this application's own recorded transactions. Read-only: nothing here changes stock, payments or the accounts.`
- L53 [jsx-attr:label]: `History window`
- L56 [jsx-text]: `Analysing`
- L66 [jsx-text]: `The analysis could not be produced`
- L68 [jsx-text]: `This is a failure to compute, not an absence of activity. The dashboards and reports are unaffected — they do not depend on these models.`
- L77 [jsx-text]: `Try again`
- L84 [jsx-text]: `The intelligence service is switched off`
- L88 [jsx-text]: `Every financial figure on every other screen is unaffected — those are computed by the reporting layer, not by these models.`
- L121 [jsx-text]: `Trained models`
- L124 [jsx-text]: `What the forecast was built from, and how wrong it has been`
- L133 [jsx-text]: `No model has been trained yet. One is trained the first time a forecast is requested with enough history behind it.`
- L171 [hardcoded-locale-format]: `Number(model.sampleSize ?? 0).toLocaleString`
- L188 [jsx-text]: `Accuracy is measured by backtesting on held-out history in chronological order — the model is fitted on the earlier part of the series and s`
- L202 [jsx-text]: `What this service will not do`

### frontend/src/app/(dashboard)/reports/financial/page.tsx (15)
- L28 [jsx-attr:title]: `Income & Cash Flow`
- L29 [jsx-attr:subtitle]: `Money actually received and actually paid — completed payments and approved expenses only`
- L32 [prop:label]: `Date`
- L33 [prop:label]: `Reference`
- L34 [prop:label]: `Direction`
- L35 [prop:label]: `Party type`
- L36 [prop:label]: `Party`
- L37 [prop:label]: `Against`
- L38 [prop:label]: `Channel`
- L39 [prop:label]: `Amount`
- L40 [prop:label]: `Bank reference`
- L49 [jsx-attr:title]: `Cash In`
- L56 [jsx-attr:title]: `Paid to Suppliers`
- L63 [jsx-attr:title]: `Operating Expenses`
- L70 [jsx-attr:title]: `Net Cash Flow`

### frontend/src/app/(dashboard)/accountant/trial-balance/page.tsx (14)
- L44 [jsx-text]: `You do not have permission to view the Trial Balance.`
- L52 [jsx-attr:title]: `Trial Balance`
- L53 [jsx-attr:subtitle]: `Verification of general ledger debit and credit equality`
- L76 [jsx-text]: `Export CSV`
- L85 [jsx-text]: `Refresh`
- L124 [jsx-text]: `Total Debits`
- L128 [jsx-text]: `Total Credits`
- L140 [jsx-text]: `Account Code`
- L141 [jsx-text]: `Account Title`
- L142 [jsx-text]: `Category`
- L143 [jsx-text]: `Debit Balance (ETB)`
- L144 [jsx-text]: `Credit Balance (ETB)`
- L158 [jsx-text]: `No account balances found.`
- L184 [jsx-text]: `Trial Balance Totals:`

### frontend/src/app/(dashboard)/finance/payments/page.tsx (13)
- L135 [prop:label]: `Date`
- L141 [prop:label]: `Reference`
- L147 [jsx-text]: `ext:`
- L152 [prop:label]: `Type`
- L161 [prop:label]: `Party`
- L175 [prop:label]: `Method`
- L182 [prop:label]: `Amount`
- L204 [jsx-attr:title]: `Payments`
- L205 [jsx-attr:subtitle]: `Track money received from customers and payments made to suppliers`
- L209 [jsx-attr:title]: `Total Received`
- L210 [jsx-attr:title]: `Total Paid Out`
- L211 [jsx-attr:title]: `Net Movement`
- L214 [jsx-attr:title]: `Pending Collection`

### frontend/src/app/(dashboard)/sales/approvals/page.tsx (13)
- L108 [prop:label]: `Sale`
- L122 [prop:label]: `Request`
- L126 [jsx-text]: `Void`
- L129 [jsx-text]: `Refund`
- L131 [jsx-text]: `Settled`
- L136 [prop:label]: `Reason given`
- L142 [jsx-text]: `No reason supplied`
- L148 [prop:label]: `Amount`
- L157 [prop:label]: `Raised by`
- L162 [prop:label]: `State`
- L177 [jsx-attr:title]: `Sale Approvals`
- L178 [jsx-attr:subtitle]: `Void and refund requests waiting on a decision. Nothing changes until approved.`
- L204 [jsx-text]: `Already settled`

### frontend/src/components/chat/ChatThread.tsx (13)
- L108 [jsx-text]: `Ask a question. The answer is built from live records and states the period it covers.`
- L128 [jsx-text]: `Looking up the records…`
- L136 [jsx-text]: `That question could not be answered.`
- L148 [jsx-text]: `Try again`
- L181 [jsx-text]: `Ask a question`
- L194 [jsx-attr:aria-label]: `Send question`
- L216 [jsx-text]: `Assistant`
- L218 [jsx-text]: `Figure corrected`
- L346 [jsx-text]: `per`
- L383 [jsx-text]: `Total`
- L393 [jsx-text]: `Outstanding`
- L503 [jsx-text]: `Period:`
- L514 [jsx-text]: `See the report`

### frontend/src/app/(dashboard)/reports/ai/queries/page.tsx (12)
- L45 [jsx-text]: `The assistant query log requires the query-log permission.`
- L63 [jsx-attr:title]: `Assistant Queries`
- L64 [jsx-attr:subtitle]: `Every question asked of the assistant, what it resolved to, and whether it was answered`
- L70 [jsx-text]: `The query log could not be loaded. That is a failure to reach the server, not an absence of queries.`
- L74 [jsx-text]: `Try again`
- L84 [jsx-text]: `Nothing has been asked yet. This is an empty answer, not a missing one.`
- L149 [jsx-text]: `Page`
- L149 [jsx-text]: `of`
- L150 [hardcoded-locale-format]: `(data?.total ?? 0).toLocaleString`
- L150 [jsx-text]: `queries`
- L159 [jsx-text]: `Previous`
- L167 [jsx-text]: `Next`

### frontend/src/app/(dashboard)/audit-logs/page.tsx (11)
- L18 [prop:label]: `Timestamp`
- L19 [prop:label]: `User`
- L20 [prop:label]: `Action`
- L23 [prop:label]: `Entity`
- L32 [prop:label]: `Change / Details`
- L41 [prop:label]: `Branch`
- L42 [prop:label]: `Outcome`
- L43 [prop:label]: `Correlation`
- L44 [prop:label]: `IP Address`
- L51 [jsx-attr:title]: `Audit Logs`
- L51 [jsx-attr:subtitle]: `System activity and security trail`

### frontend/src/components/ai/ForecastChart.tsx (11)
- L72 [jsx-text]: `Sales forecast`
- L87 [jsx-text]: `Sales forecast`
- L93 [jsx-text]: `Not enough trading history to forecast`
- L111 [jsx-text]: `Sales forecast`
- L114 [jsx-text]: `days of recorded sales ·`
- L241 [jsx-text]: `a day`
- L246 [jsx-text]: `% on held-out data)`
- L250 [jsx-text]: `percentage error unavailable — some days had no sales`
- L260 [jsx-text]: `How this forecast was produced`
- L267 [jsx-text]: `Over this period sales have`
- L273 [jsx-text]: `The shaded range is a prediction interval: a forecast is a range, not a promise, and the band widens the further ahead it reaches.`

### frontend/src/app/(dashboard)/inventory/approvals/page.tsx (10)
- L87 [prop:label]: `Product`
- L97 [prop:label]: `Request`
- L106 [prop:label]: `Change`
- L116 [prop:label]: `Warehouse`
- L119 [prop:label]: `Submitted by`
- L129 [prop:label]: `Note`
- L137 [jsx-attr:title]: `Stock Approvals`
- L138 [jsx-attr:subtitle]: `Adjustments and stock counts waiting for sign-off. Stock does not move until approved.`
- L166 [jsx-attr:title]: `Approve and apply to stock`
- L175 [jsx-attr:title]: `Reject and leave stock unchanged`

### frontend/src/components/payments/ChapaPayButton.tsx (10)
- L206 [jsx-attr:label]: `Amount (ETB)`
- L214 [jsx-attr:aria-label]: `Chapa payment amount`
- L219 [jsx-attr:label]: `Customer Phone`
- L221 [jsx-attr:placeholder]: `09XXXXXXXX or 07XXXXXXXX`
- L225 [jsx-attr:aria-label]: `Chapa customer phone`
- L230 [jsx-attr:label]: `Customer Email (optional)`
- L236 [jsx-attr:aria-label]: `Chapa customer email`
- L244 [jsx-attr:aria-label]: `Pay with Chapa`
- L257 [jsx-text]: `Reconcile existing checkout`
- L261 [jsx-text]: `You'll be redirected to Chapa's secure checkout. Payment is recorded only after verification.`

### frontend/src/app/(dashboard)/inventory/movements/page.tsx (9)
- L51 [prop:label]: `Date`
- L52 [prop:label]: `Reference`
- L53 [prop:label]: `Product`
- L56 [prop:label]: `Type`
- L63 [prop:label]: `Direction`
- L83 [prop:label]: `Qty`
- L94 [prop:label]: `Note`
- L101 [jsx-attr:title]: `Movements`
- L101 [jsx-attr:subtitle]: `All inventory in/out transactions`

### frontend/src/app/(dashboard)/reports/ai/models/page.tsx (9)
- L58 [jsx-text]: `Model evaluation requires the model permission.`
- L67 [jsx-attr:title]: `Model Evaluation`
- L68 [jsx-attr:subtitle]: `Every trained model with its training period, sample size and measured error on held-out data`
- L74 [jsx-text]: `Model history could not be loaded. That is a failure to reach the server, not an absence of models.`
- L78 [jsx-text]: `Try again`
- L90 [jsx-text]: `No model has been trained yet`
- L93 [jsx-text]: `A model is trained the first time a forecast is requested with enough recorded history behind it. Until then the system says so rather than `
- L103 [jsx-text]: `Active models`
- L145 [hardcoded-locale-format]: `Number(model.sampleSize ?? 0).toLocaleString`

### frontend/src/components/ui/DateRangeFilter.tsx (9)
- L73 [prop:label]: `Last 30 days`
- L74 [prop:label]: `Last 90 days`
- L75 [prop:label]: `This month`
- L76 [prop:label]: `Last month`
- L77 [prop:label]: `Last year`
- L122 [jsx-text]: `From date`
- L134 [jsx-text]: `to`
- L136 [jsx-text]: `To date`
- L170 [jsx-text]: `Start date is after the end date`

### frontend/src/app/(auth)/login/page.tsx (8)
- L143 [prop:label]: `Products`
- L144 [prop:label]: `Sales`
- L145 [prop:label]: `Purchases`
- L146 [prop:label]: `Reports`
- L156 [jsx-text]: `Complete Inventory Control`
- L159 [jsx-text]: `Track products, manage sales, handle purchases, and generate powerful financial reports — all in one place.`
- L165 [jsx-text]: `Real-time business intelligence`
- L306 [jsx-text]: `StockFlow. All rights reserved.`

### frontend/src/components/payments/ChapaRefundButton.tsx (7)
- L86 [jsx-text]: `Refund via Chapa`
- L89 [jsx-text]: `Available only after the sale refund has been approved. Gateway execution is separate from the manual refund record.`
- L94 [jsx-attr:label]: `Amount (ETB)`
- L105 [jsx-attr:label]: `Reason`
- L113 [jsx-text]: `Initiate refund`
- L117 [jsx-text]: `Verify refund`
- L122 [jsx-text]: `Status:`

### frontend/src/app/layout.tsx (3)
- L18 [prop:description]: `StockFlow is a multi-tenant inventory and business management system with warehouse-based inventory, sales, payments, accounting, and point-`
- L26 [prop:description]: `StockFlow is a multi-tenant inventory and business management system with warehouse-based inventory, sales, payments, accounting, and point-`
- L36 [prop:description]: `StockFlow is a multi-tenant inventory and business management system with warehouse-based inventory, sales, payments, accounting, and point-`

### frontend/src/components/ui/ErrorBoundary.tsx (3)
- L88 [jsx-text]: `Something in the data this page received was not in the expected shape. The rest of the application is unaffected.`
- L100 [jsx-text]: `Try again`
- L103 [jsx-text]: `Reload page`

### frontend/src/app/(auth)/signup/page.tsx (2)
- L23 [prop:message]: `Passwords do not match`
- L366 [jsx-text]: `StockFlow. All rights reserved.`

### frontend/src/components/layout/LazyChatbot.tsx (2)
- L36 [jsx-attr:aria-label]: `Open chatbot`
- L38 [jsx-attr:title]: `Open chatbot`

### frontend/src/components/ui/ConfirmDialog.tsx (1)
- L30 [jsx-text]: `Cancel`

### frontend/src/components/ui/Modal.tsx (1)
- L49 [jsx-attr:aria-label]: `Close dialog`

### frontend/src/components/ui/QueryErrorNotice.tsx (1)
- L19 [jsx-text]: `Some data could not be loaded.`

### frontend/src/lib/api/apiErrors.ts (1)
- L225 [prop:message]: `Unexpected error`

## E. Backend Hardcoded User-Facing Messages (539)

### backend/src/main/java/com/inventory/backend/chapa/ChapaPaymentService.java (32)
- L145: `throw new ChapaPaymentException("Only ETB is supported for Chapa in this flow (got " + currency + ")");`
- L175: `throw new ChapaInitializationException("Chapa returned an unsafe checkout URL", null, true);`
- L193: `throw new ChapaInitializationException("Chapa initialization was rejected", e, false, txRef);`
- L212: `throw new ChapaInitializationException("Chapa initialization outcome is unresolved", e, true, txRef);`
- L278: `throw new ChapaPaymentException("Idempotency key reused with a different amount");`
- L281: `throw new ChapaPaymentException("Idempotency key reused with a different currency");`
- L284: `throw new ChapaPaymentException("Idempotency key reused with a different sale");`
- L331: `throw new ChapaPaymentException("Enter a valid customer email address or leave it blank.");`
- L438: `throw new ChapaPaymentException("Idempotency key reused with a different amount");`
- L441: `throw new ChapaPaymentException("Idempotency key reused with a different currency");`
- L452: `throw new ChapaPaymentException("Concurrent initialization conflict; retry", null);`
- L457: `throw new ChapaPaymentException("Sale is cancelled; cannot take a Chapa payment");`
- L460: `throw new ChapaPaymentException("Sale has been refunded; cannot take a Chapa payment");`
- L547: `throw new ChapaTransactionNotFoundException("A transaction reference is required");`
- L558: `throw new ChapaAccessDeniedException("Transaction does not belong to this tenant");`
- L831: `throw new ChapaTransactionNotFoundException("A transaction reference is required");`
- L870: `throw new ChapaAccessDeniedException("Transaction does not belong to this tenant");`
- L903: `throw new ChapaTransactionNotFoundException("Sale not found for transaction");`
- L947: `throw new ChapaAccessDeniedException("Transaction does not belong to this tenant");`
- L950: `throw new ChapaTransactionNotFoundException("Sale not found for transaction");`
- L1373: `throw new IllegalStateException("SHA-256 unavailable", e);`
- L1395: `throw new ChapaAccessDeniedException("Transaction does not belong to this tenant");`
- L1426: `throw new ChapaConfigurationException("Chapa is disabled (CHAPA_ENABLED=false); use manual payment methods");`
- L1429: `throw new ChapaConfigurationException("CHAPA_SECRET_KEY is not configured");`
- L1435: `throw new ChapaPaymentException("saleOrderId is required");`
- L1442: `throw new ChapaPaymentException("A positive amount is required");`
- L1445: `throw new ChapaPaymentException("Amount must have at most 2 decimal places");`
- L1449: `throw new ChapaPaymentException("Amount must be positive");`
- L1452: `throw new ChapaPaymentException("Amount exceeds maximum");`
- L1473: `throw new ChapaAccessDeniedException("Sale does not belong to this tenant");`
- L1476: `throw new ChapaAccessDeniedException("Authentication required");`
- L1479: `throw new ChapaAccessDeniedException("Sale is outside your permitted branch/warehouse");`

### backend/src/main/java/com/inventory/backend/dto/CrmDTO.java (26)
- L52: `@NotBlank(message = "A contact name is required.")`
- L53: `@Size(max = 120, message = "Contact name must not exceed 120 characters.")`
- L55: `@Size(max = 120, message = "Company name must not exceed 120 characters.")`
- L57: `@Email(message = "Email must be a valid address.")`
- L58: `@Size(max = 120, message = "Email must not exceed 120 characters.")`
- L60: `@Size(max = 40, message = "Phone must not exceed 40 characters.")`
- L62: `@Size(max = 40, message = "Source must not exceed 40 characters.")`
- L64: `@DecimalMin(value = "0.0", message = "Expected value must not be negative.")`
- L68: `@Size(max = 1000, message = "Notes must not exceed 1000 characters.")`
- L72: `@NotBlank(message = "A title is required.")`
- L73: `@Size(max = 120, message = "Title must not exceed 120 characters.")`
- L76: `@Size(max = 40, message = "Stage must not exceed 40 characters.")`
- L78: `@DecimalMin(value = "0.0", message = "Amount must not be negative.")`
- L80: `@DecimalMin(value = "0.0", message = "Probability must be 0-100.")`
- L83: `@DecimalMin(value = "0.0", message = "Commission rate must be 0-100.")`
- L87: `@Size(max = 1000, message = "Notes must not exceed 1000 characters.")`
- L91: `@NotNull(message = "A product id is required on each quotation line.")`
- L93: `@NotNull(message = "A quantity is required on each quotation line.")`
- L94: `@Min(value = 1, message = "Quotation line quantity must be at least 1.")`
- L96: `@NotNull(message = "A unit price is required on each quotation line.")`
- L97: `@DecimalMin(value = "0.0", message = "Unit price must not be negative.")`
- L102: `@DecimalMin(value = "0.0", message = "Discount must not be negative.")`
- L104: `@DecimalMin(value = "0.0", message = "Tax must not be negative.")`
- L106: `@NotEmpty(message = "A quotation needs at least one line.")`
- L111: `@NotBlank(message = "A payout reference is required.")`
- L112: `@Size(max = 120, message = "Payout reference must not exceed 120 characters.")`

### backend/src/main/java/com/inventory/backend/service/CrmService.java (24)
- L47: `throw new IllegalArgumentException("A lead contact name is required.");`
- L78: `throw new IllegalArgumentException("This lead cannot be converted in its current state.");`
- L81: `throw new IllegalArgumentException("Opportunity details are required.");`
- L116: `throw new IllegalArgumentException("Lead status must be NEW, QUALIFIED, or DISQUALIFIED.");`
- L119: `throw new IllegalArgumentException("A converted lead cannot be moved back to the lead pipeline.");`
- L136: `throw new IllegalArgumentException("An opportunity title is required.");`
- L162: `if (request == null) throw new IllegalArgumentException("Opportunity updates are required.");`
- L187: `throw new IllegalArgumentException("An opportunity and at least one quotation line are required.");`
- L192: `throw new IllegalArgumentException("A quotation validity date cannot be in the past.");`
- L195: `throw new IllegalArgumentException("A lost opportunity cannot be quoted.");`
- L199: `if (customer == null) throw new IllegalArgumentException("Link a customer before creating a quotation.");`
- L201: `throw new IllegalArgumentException("Quotation customer must match the opportunity customer.");`
- L215: `throw new IllegalArgumentException("Each quotation line needs a product, positive quantity, and positive unit price.");`
- L219: `if (!product.isActive()) throw new IllegalArgumentException("Inactive products cannot be quoted.");`
- L231: `throw new IllegalArgumentException("Quotation discount cannot exceed the line subtotal.");`
- L239: `throw new IllegalArgumentException("The quotation tax amount changed. Refresh the quote and retry.");`
- L256: `throw new IllegalArgumentException("Quotation status must be SENT, ACCEPTED, or REJECTED before conversion.");`
- L260: `throw new IllegalArgumentException("An expired quotation cannot be accepted.");`
- L275: `throw new IllegalArgumentException("Only an accepted quotation can be converted to a sale.");`
- L278: `throw new IllegalArgumentException("An expired quotation cannot be converted.");`
- L333: `throw new IllegalArgumentException("A payout reference is required to record a manual commission payout.");`
- L343: `throw new IllegalArgumentException("Only an earned commission can be marked paid.");`
- L433: `throw new IllegalArgumentException("Record is not available in the selected branch.");`
- L477: `throw new IllegalArgumentException("Opportunity stage is invalid.");`

### backend/src/main/java/com/inventory/backend/service/SaleOrderService.java (21)
- L432: `throw new BusinessRuleViolationException("BRANCH_WAREHOUSE_MISMATCH",`
- L443: `throw new IllegalArgumentException("Warehouse is inactive: id=" + selected.getId());`
- L497: `throw new IllegalArgumentException("A sale must contain at least one item.");`
- L513: `throw new BusinessRuleViolationException("WAREHOUSE_MISMATCH",`
- L518: `throw new BusinessRuleViolationException("BRANCH_MISMATCH",`
- L616: `throw new IllegalArgumentException("productId is required on every sale line.");`
- L620: `throw new IllegalArgumentException("Product not found: id=" + i.getProductId());`
- L628: `throw new IllegalArgumentException("Product '" + p.getName() + "' is not active and cannot be sold.");`
- L631: `throw new BusinessRuleViolationException("INVALID_SELLING_PRICE",`
- L635: `throw new IllegalArgumentException("Quantity must be at least 1 for product: " + p.getName());`
- L638: `throw new IllegalArgumentException("A selling price greater than zero is required for product: " + p.getName());`
- L642: `throw new BusinessRuleViolationException("PRICE_OVERRIDE_NOT_AUTHORIZED",`
- L647: `throw new BusinessRuleViolationException("PRICE_BELOW_MINIMUM",`
- L666: `throw new IllegalArgumentException("Line discount cannot be negative for product: " + p.getName());`
- L670: `throw new IllegalArgumentException("Line discount cannot exceed the line total for product: " + p.getName());`
- L693: `throw new IllegalArgumentException("Order discount cannot be negative.");`
- L696: `throw new IllegalArgumentException("The order discount cannot exceed the subtotal.");`
- L704: `throw new BusinessRuleViolationException("POS_TAX_MISMATCH",`
- L719: `throw new BusinessRuleViolationException("CREDIT_LIMIT_EXCEEDED",`
- L733: `throw new IllegalArgumentException("Amount received cannot be negative.");`
- L828: `throw new BusinessRuleViolationException("DISCOUNT_NOT_AUTHORIZED",`

### backend/src/main/java/com/inventory/backend/service/AccountingService.java (19)
- L159: `throw new IllegalArgumentException("Account with code " + req.code() + " already exists");`
- L202: `throw new IllegalStateException("System accounts cannot be deleted as they are mapped to operational workflows");`
- L205: `throw new IllegalStateException("Account cannot be deleted because it contains posted or drafted journal entries");`
- L210: `throw new IllegalStateException("Account cannot be deleted while child accounts reference it");`
- L246: `throw new BusinessRuleViolationException("ACCOUNTING_PERIOD_CLOSED",`
- L305: `throw new IllegalStateException("Period closing entry did not balance for " + ym);`
- L329: `throw new IllegalStateException("Accounting period " + ym + " is already OPEN.");`
- L382: `throw new BusinessRuleViolationException("ACCOUNTING_PERIOD_CLOSED",`
- L407: `throw new IllegalArgumentException("A journal already exists for this source transaction.");`
- L433: `throw new IllegalArgumentException("Journal line debit and credit must be non-negative.");`
- L436: `throw new IllegalArgumentException("A journal line cannot have both non-zero debit and credit.");`
- L466: `throw new IllegalStateException("Only DRAFT journal entries can be posted. Current status: " + entry.getStatus());`
- L479: `throw new IllegalStateException("Journal header totals do not match its lines; entry cannot be posted.");`
- L482: `throw new IllegalArgumentException("Journal entry amount must be greater than zero");`
- L507: `throw new IllegalStateException("Only POSTED journal entries can be reversed");`
- L510: `throw new IllegalArgumentException("A reversal reason is required.");`
- L624: `throw new IllegalArgumentException("Either accountId or accountCode must be provided");`
- L641: `throw new IllegalStateException("Operational sync requires review of existing source-linked draft journals first.");`
- L1206: `throw new IllegalStateException("Operational journal " + entry.getEntryNumber() + " is unbalanced (" + totalD + " vs " +`

### backend/src/main/java/com/inventory/backend/service/ManufacturingService.java (19)
- L46: `throw new IllegalArgumentException("A BOM needs a finished product, name, and at least one component.");`
- L50: `if (!output.isActive()) throw new IllegalArgumentException("Inactive products cannot be manufactured.");`
- L52: `if (batchSize <= 0) throw new IllegalArgumentException("BOM batch size must be positive.");`
- L58: `throw new IllegalArgumentException("BOM components must be unique and have positive quantities.");`
- L61: `throw new IllegalArgumentException("A finished product cannot be its own BOM component.");`
- L84: `throw new IllegalArgumentException("Inactive products cannot be BOM components.");`
- L109: `throw new IllegalArgumentException("A BOM, warehouse, and positive production quantity are required.");`
- L112: `throw new IllegalArgumentException("An idempotency key is required to create a production order.");`
- L116: `throw new IllegalArgumentException("The idempotency key cannot exceed 100 characters.");`
- L124: `throw new IllegalArgumentException("This idempotency key was already used for a different production order.");`
- L132: `if (!"ACTIVE".equals(bom.getStatus())) throw new IllegalArgumentException("Only an active BOM can be used.");`
- L134: `throw new IllegalArgumentException("Production quantity must be a multiple of BOM batch size "`
- L186: `throw new IllegalArgumentException("Only a planned production order can be started.");`
- L199: `throw new IllegalArgumentException("Only a planned or in-progress production order can be completed.");`
- L203: `throw new IllegalStateException("Production movements exist but the order is not completed; investigate before retrying.`
- L241: `throw new IllegalArgumentException("Only an open production order can be cancelled.");`
- L279: `throw new IllegalStateException("A production component movement already exists; investigate before retrying.");`
- L303: `throw new IllegalArgumentException("Record is not available in the selected branch.");`
- L310: `throw new IllegalArgumentException("Production warehouse is not in the selected branch.");`

### backend/src/main/java/com/inventory/backend/service/POSContextService.java (17)
- L102: `throw new AccessDeniedException("Your account is not active. Contact an administrator.");`
- L107: `throw new AccessDeniedException("Your account is not assigned to an organization.");`
- L114: `throw new AccessDeniedException("Your organization is inactive. Contact an administrator.");`
- L121: `throw new AccessDeniedException("You do not have permission to sell (SALE_CREATE).");`
- L159: `throw new BusinessRuleViolationException("NO_ASSIGNED_BRANCH",`
- L166: `throw new BusinessRuleViolationException("NO_ASSIGNED_BRANCH",`
- L170: `throw new AccessDeniedException("Your assigned branch belongs to a different organization.");`
- L173: `throw new BusinessRuleViolationException("BRANCH_DISABLED",`
- L177: `throw new BusinessRuleViolationException("BRANCH_NOT_SELLING",`
- L191: `throw new BusinessRuleViolationException("NO_DEFAULT_SELLING_WAREHOUSE",`
- L201: `throw new BusinessRuleViolationException("WAREHOUSE_BRANCH_MISMATCH",`
- L205: `throw new AccessDeniedException("The default selling warehouse belongs to a different organization.");`
- L208: `throw new BusinessRuleViolationException("WAREHOUSE_DISABLED",`
- L212: `throw new BusinessRuleViolationException("WAREHOUSE_DISABLED",`
- L216: `throw new BusinessRuleViolationException("WAREHOUSE_NOT_SELLING",`
- L228: `throw new AuthenticationCredentialsNotFoundException("Authentication is required.");`
- L236: `throw new AuthenticationCredentialsNotFoundException("Authenticated user could not be resolved.");`

### backend/src/main/java/com/inventory/backend/chapa/ChapaRestClient.java (16)
- L89: `throw new ChapaInitializationException("Chapa service error during initialization (ambiguous)", null, true);`
- L130: `throw new ChapaVerificationUnavailableException("Cannot verify a blank transaction reference");`
- L186: `throw new ChapaApiException("Original Chapa payment reference is required for a refund", -1, null);`
- L203: `throw new ChapaApiException("Chapa rejected refund request", res.getStatusCode().value(), null);`
- L206: `throw new ChapaVerificationUnavailableException("Chapa refund service error");`
- L210: `throw new ChapaApiException("Chapa returned an invalid refund response", -1, null);`
- L218: `throw new ChapaVerificationUnavailableException("Chapa refund initiation timed out", e);`
- L220: `throw new ChapaApiException("Chapa refund initiation failed", -1, null);`
- L228: `throw new ChapaVerificationUnavailableException("A refund id is required");`
- L236: `throw new ChapaApiException("Chapa rejected refund verification", res.getStatusCode().value(), null);`
- L239: `throw new ChapaVerificationUnavailableException("Chapa refund verification service error");`
- L243: `throw new ChapaVerificationUnavailableException("Chapa returned an empty refund verification response");`
- L249: `throw new ChapaVerificationUnavailableException("Chapa refund verification timed out", e);`
- L251: `throw new ChapaVerificationUnavailableException("Chapa refund verification failed", e);`
- L262: `throw new ChapaConfigurationException("Chapa is disabled");`
- L266: `throw new ChapaConfigurationException("CHAPA_SECRET_KEY is not configured");`

### backend/src/main/java/com/inventory/backend/service/PayrollService.java (16)
- L43: `throw new IllegalArgumentException("basicSalary and effectiveFrom are required.");`
- L61: `if (month < 1 || month > 12) throw new IllegalArgumentException("month must be between 1 and 12.");`
- L99: `throw new BusinessRuleViolationException("PAYROLL_PERIOD_CLOSED",`
- L123: `throw new IllegalArgumentException("This payroll period is already " + period.getStatus().toLowerCase() + ".");`
- L130: `throw new IllegalStateException("Payroll cannot finalize until the effective employment-tax brackets and applicable pens`
- L140: `throw new IllegalStateException("Payroll cannot finalize until effective employment-tax brackets and applicable pension `
- L152: `throw new IllegalStateException("Payroll cannot finalize without verified effective employment-tax brackets.");`
- L172: `throw new IllegalArgumentException("This payroll period has already been paid.");`
- L175: `throw new IllegalStateException("Payroll period must be finalized before recording payment.");`
- L213: `throw new AccessDeniedException("You are not authorized to view this employee's payslip.");`
- L303: `throw new IllegalStateException("Payroll invariant violated: Gross " + gross + " - Deductions " + deductions + " != Net `
- L327: `throw new IllegalStateException("Effective employee and employer pension rules are required for " + month + ".");`
- L338: `throw new IllegalStateException("Employment income-tax rules require verification for " + month + ".");`
- L342: `throw new IllegalStateException("Employment income-tax brackets are incomplete for " + month + ".");`
- L359: `throw new IllegalStateException("No effective employment income-tax brackets are configured for " + month + ".");`
- L373: `throw new IllegalStateException("No verified effective rule " + code + " for " + month + ".");`

### backend/src/main/java/com/inventory/backend/chapa/ChapaRefundService.java (15)
- L87: `throw new ChapaPaymentException("A transaction reference is required for a refund");`
- L90: `throw new ChapaPaymentException("A refund idempotency key is required");`
- L129: `throw new ChapaPaymentException("Chapa rejected the refund; no refund recorded", e);`
- L142: `throw new ChapaAccessDeniedException("Transaction does not belong to this tenant");`
- L145: `throw new ChapaPaymentException("Only a verified, completed Chapa payment can be refunded");`
- L149: `throw new ChapaTransactionNotFoundException("Sale not found for refund");`
- L154: `throw new ChapaAccessDeniedException("SALE_REFUND_APPROVE is required to execute a refund");`
- L158: `throw new ChapaPaymentException("Refund must be requested and approved before gateway execution");`
- L161: `throw new ChapaPaymentException("The original Chapa payment reference is unavailable; cannot refund");`
- L169: `throw new ChapaPaymentException("Refund idempotency key reused with different parameters");`
- L177: `throw new ChapaPaymentException("Refund exceeds the remaining captured amount");`
- L291: `throw new ChapaAccessDeniedException("Refund does not belong to this tenant");`
- L302: `throw new ChapaPaymentException("This refund was not accepted by Chapa; cannot verify");`
- L338: `throw new ChapaAccessDeniedException("Refund does not belong to this tenant");`
- L360: `throw new ChapaConfigurationException("Chapa is disabled");`

### backend/src/main/java/com/inventory/backend/dto/HrDTO.java (15)
- L31: `@NotNull(message = "An employee is required.")`
- L33: `@NotNull(message = "A work date is required.")`
- L36: `@Size(max = 20, message = "Status must not exceed 20 characters.")`
- L38: `@Size(max = 500, message = "Notes must not exceed 500 characters.")`
- L42: `@NotNull(message = "An employee is required.")`
- L44: `@NotBlank(message = "A leave type is required.")`
- L45: `@Size(max = 40, message = "Leave type must not exceed 40 characters.")`
- L47: `@NotNull(message = "A start date is required.")`
- L49: `@NotNull(message = "An end date is required.")`
- L51: `@Size(max = 500, message = "Reason must not exceed 500 characters.")`
- L55: `@NotNull(message = "An employee is required.")`
- L57: `@NotBlank(message = "A contract type is required.")`
- L58: `@Size(max = 40, message = "Contract type must not exceed 40 characters.")`
- L60: `@NotNull(message = "A start date is required.")`
- L63: `@Size(max = 1000, message = "Notes must not exceed 1000 characters.")`

### backend/src/main/java/com/inventory/backend/service/HrService.java (14)
- L49: `throw new IllegalArgumentException("The attendance end date cannot be before its start date.");`
- L60: `throw new IllegalArgumentException("An employee and work date are required.");`
- L63: `throw new IllegalArgumentException("Attendance cannot be recorded for a future date.");`
- L68: `throw new IllegalArgumentException("Attendance status must be PRESENT, ABSENT, REMOTE, or HOLIDAY.");`
- L72: `throw new IllegalArgumentException("Check-out time cannot be before check-in time.");`
- L81: `throw new IllegalArgumentException("Attendance for this employee and date is already recorded in another branch.");`
- L109: `throw new IllegalArgumentException("Employee, leave type, start date, and end date are required.");`
- L112: `throw new IllegalArgumentException("Leave end date cannot be before its start date.");`
- L132: `throw new IllegalArgumentException("Only a pending leave request can be reviewed.");`
- L157: `throw new IllegalArgumentException("Employee, contract type, and start date are required.");`
- L160: `throw new IllegalArgumentException("Contract end date cannot be before its start date.");`
- L182: `throw new IllegalArgumentException("Only an active employment contract can be terminated.");`
- L202: `throw new IllegalArgumentException("Employee is not assigned to the selected branch.");`
- L217: `throw new IllegalArgumentException("Record is not available in the selected branch.");`

### backend/src/main/java/com/inventory/backend/service/UserService.java (14)
- L119: `throw new IllegalArgumentException("Username already exists");`
- L121: `throw new IllegalArgumentException("Email address is already registered.");`
- L123: `throw new IllegalArgumentException("Employee ID already exists.");`
- L174: `throw new IllegalArgumentException("Email address is already registered.");`
- L176: `throw new IllegalArgumentException("Employee ID already exists.");`
- L235: `throw new IllegalArgumentException("You cannot remove your own account.");`
- L248: `throw new IllegalArgumentException("Temporary password must be at least 8 characters.");`
- L266: `throw new IllegalArgumentException("Permissions list is required.");`
- L276: `throw new IllegalArgumentException("Unknown permission: " + permName);`
- L290: `throw new AccessDeniedException("You cannot grant permission you do not hold: " + permName);`
- L324: `throw new IllegalArgumentException("Permission name is required.");`
- L336: `throw new IllegalArgumentException("Permission name is required.");`
- L410: `throw new IllegalArgumentException("Invalid status: " + status);`
- L416: `throw new IllegalArgumentException("Role is required.");`

### backend/src/main/java/com/inventory/backend/dto/ManufacturingDTO.java (13)
- L18: `@NotNull(message = "A component product is required.")`
- L20: `@NotNull(message = "A component quantity is required.")`
- L21: `@Min(value = 1, message = "Component quantity must be at least 1.")`
- L23: `@Size(max = 255, message = "Notes must not exceed 255 characters.")`
- L27: `@NotNull(message = "A product is required.")`
- L29: `@Size(max = 120, message = "Name must not exceed 120 characters.")`
- L31: `@Min(value = 1, message = "Batch size must be at least 1.")`
- L33: `@NotEmpty(message = "A bill of materials needs at least one component.")`
- L47: `@NotNull(message = "A bill of materials is required.")`
- L49: `@NotNull(message = "A warehouse is required.")`
- L51: `@NotNull(message = "A production quantity is required.")`
- L52: `@Min(value = 1, message = "Production quantity must be at least 1.")`
- L55: `@Size(max = 100, message = "Idempotency key must not exceed 100 characters.")`

### backend/src/main/java/com/inventory/backend/service/PurchaseOrderService.java (13)
- L85: `throw new IllegalArgumentException("A purchase order must contain at least one item.");`
- L123: `throw new IllegalArgumentException("Purchase quantity must be at least 1.");`
- L126: `throw new IllegalArgumentException("A non-negative unit cost is required for each purchase line.");`
- L322: `throw new IllegalArgumentException("Supply at least one line and a quantity to receive.");`
- L333: `throw new IllegalArgumentException("A receipt quantity must be a positive number.");`
- L434: `throw new IllegalArgumentException("A cancelled purchase order cannot be received.");`
- L437: `throw new IllegalArgumentException("A rejected purchase order cannot be received.");`
- L440: `throw new IllegalArgumentException("A returned purchase order cannot be received.");`
- L443: `throw new IllegalArgumentException("This purchase order has already been received in full.");`
- L462: `throw new IllegalArgumentException("This purchase order has no lines to receive.");`
- L485: `throw new IllegalArgumentException("This purchase order is already cancelled.");`
- L488: `throw new IllegalArgumentException("A " + status.toLowerCase() + " purchase order cannot be cancelled.");`
- L537: `throw new AccessDeniedException("You do not have permission to perform this purchase operation.");`

### backend/src/main/java/com/inventory/backend/dto/TaxRuleRequest.java (11)
- L30: `@NotBlank(message = "A tax rule code is required.")`
- L31: `@Size(max = 80, message = "Code must not exceed 80 characters.")`
- L34: `@NotBlank(message = "A tax rule name is required.")`
- L35: `@Size(max = 120, message = "Name must not exceed 120 characters.")`
- L38: `@NotBlank(message = "A tax rule type is required.")`
- L39: `@Size(max = 50, message = "Type must not exceed 50 characters.")`
- L42: `@NotNull(message = "A tax rate is required.")`
- L43: `@DecimalMin(value = "0.0", message = "Tax rate must be between 0 and 1.")`
- L47: `@NotNull(message = "An effective-from date is required.")`
- L52: `@Size(max = 1000, message = "Source URL must not exceed 1000 characters.")`
- L55: `@Size(max = 4000, message = "Notes must not exceed 4000 characters.")`

### backend/src/main/java/com/inventory/backend/service/FinanceService.java (11)
- L75: `throw new IllegalArgumentException("A payment must be for a positive amount.");`
- L81: `throw new IllegalArgumentException("Sale not found: id=" + saleOrderId);`
- L187: `throw new IllegalArgumentException("A payment must be for a positive amount.");`
- L247: `throw new IllegalArgumentException("A payment must be for a positive amount.");`
- L256: `throw new IllegalArgumentException("Purchase not found: id=" + purchaseOrderId);`
- L324: `throw new IllegalArgumentException("A refund must be for a positive amount.");`
- L329: `throw new IllegalArgumentException("Sale not found: id=" + saleOrderId);`
- L333: `throw new IllegalArgumentException("Sale not found: id=" + saleOrderId);`
- L390: `throw new IllegalArgumentException("An expense must be for a positive amount.");`
- L429: `throw new IllegalArgumentException("This expense has already been approved.");`
- L432: `throw new IllegalArgumentException("This expense has been rejected and cannot be approved.");`

### backend/src/main/java/com/inventory/backend/service/StockReservationService.java (11)
- L72: `throw new IllegalArgumentException("SaleOrder must be persisted before reserving stock.");`
- L75: `throw new IllegalArgumentException("Warehouse is required for stock reservation.");`
- L78: `throw new IllegalArgumentException("Cannot reserve stock for an empty sale order.");`
- L85: `throw new AccessDeniedException("Warehouse belongs to a different organization.");`
- L88: `throw new BusinessRuleViolationException("WAREHOUSE_DISABLED",`
- L103: `throw new IllegalArgumentException("Product is required on every sale item.");`
- L107: `throw new IllegalArgumentException("Reserved quantity must be positive.");`
- L117: `throw new AccessDeniedException("Product belongs to a different organization.");`
- L120: `throw new IllegalArgumentException("Product '" + product.getName() + "' is not active and cannot be reserved.");`
- L239: `throw new IllegalStateException("Cannot consume non-active reservation id=" + sr.getId());`
- L375: `throw new IllegalArgumentException("Invalid release status: " + targetStatus);`

### backend/src/main/java/com/inventory/backend/dto/RecordBankTransactionRequest.java (8)
- L22: `@Size(max = 40, message = "Transaction date must not exceed 40 characters.")`
- L25: `@NotBlank(message = "A transaction type is required.")`
- L26: `@Size(max = 40, message = "Transaction type must not exceed 40 characters.")`
- L29: `@NotNull(message = "A transaction amount is required.")`
- L30: `@DecimalMin(value = "0.01", message = "Transaction amount must be greater than zero.")`
- L33: `@Size(max = 40, message = "Offset account code must not exceed 40 characters.")`
- L38: `@Size(max = 120, message = "Reference must not exceed 120 characters.")`
- L41: `@Size(max = 500, message = "Description must not exceed 500 characters.")`

### backend/src/main/java/com/inventory/backend/service/BankManagementService.java (8)
- L47: `throw new IllegalArgumentException("accountName and accountNumber are required.");`
- L58: `throw new IllegalArgumentException("Opening balance cannot be negative.");`
- L106: `throw new IllegalArgumentException("Transaction amount must be positive.");`
- L123: `throw new IllegalArgumentException("A distinct destination bank/cash account is required for transfers.");`
- L126: `throw new IllegalArgumentException("Insufficient balance on source account " + account.getAccountName());`
- L168: `throw new IllegalArgumentException("Insufficient balance on account " + account.getAccountName());`
- L216: `throw new IllegalArgumentException("statementEndingBalance is required.");`
- L268: `throw new EntityNotFoundException("Bank account not found: " + account.getId());`

### backend/src/main/java/com/inventory/backend/service/ReturnService.java (8)
- L66: `throw new IllegalArgumentException("Sale not found: id=" + saleOrderId);`
- L69: `throw new IllegalArgumentException("A cancelled sale cannot have goods returned against it.");`
- L72: `throw new IllegalArgumentException("A return must contain at least one line.");`
- L87: `throw new IllegalArgumentException("Line " + request.itemId()`
- L141: `throw new IllegalArgumentException("Purchase not found: id=" + purchaseOrderId);`
- L144: `throw new IllegalArgumentException("A return must contain at least one line.");`
- L159: `throw new IllegalArgumentException("Line " + request.itemId()`
- L304: `throw new IllegalArgumentException("Only a pending return can be rejected.");`

### backend/src/main/java/com/inventory/backend/dto/CreateBankAccountRequest.java (7)
- L20: `@NotBlank(message = "An account name is required.")`
- L21: `@Size(max = 120, message = "Account name must not exceed 120 characters.")`
- L24: `@Size(max = 60, message = "Account number must not exceed 60 characters.")`
- L27: `@Size(max = 120, message = "Bank name must not exceed 120 characters.")`
- L30: `@Size(max = 40, message = "Account type must not exceed 40 characters.")`
- L33: `@Size(max = 40, message = "GL account code must not exceed 40 characters.")`
- L36: `@DecimalMin(value = "0.00", message = "Opening balance must not be negative.")`

### backend/src/main/java/com/inventory/backend/dto/CreateExpenseRequest.java (7)
- L26: `@NotNull(message = "An expense amount is required.")`
- L27: `@DecimalMin(value = "0.01", message = "Expense amount must be greater than zero.")`
- L30: `@NotBlank(message = "An expense category is required.")`
- L31: `@Size(max = 100, message = "Category must not exceed 100 characters.")`
- L34: `@Size(max = 500, message = "Description must not exceed 500 characters.")`
- L43: `@Size(max = 40, message = "Transaction date must not exceed 40 characters.")`
- L46: `@Size(max = 1000, message = "Notes must not exceed 1000 characters.")`

### backend/src/main/java/com/inventory/backend/service/ArApCreditNoteService.java (7)
- L224: `throw new IllegalArgumentException("Credit note amount must be positive.");`
- L245: `if (customer == null) throw new IllegalArgumentException("customerId or saleOrderId is required for a customer credit no`
- L255: `if (supplier == null) throw new IllegalArgumentException("supplierId or purchaseOrderId is required for a supplier credi`
- L264: `throw new IllegalArgumentException("noteType must be CUSTOMER or SUPPLIER.");`
- L308: `throw new IllegalStateException("Credit note has no remaining unapplied balance.");`
- L317: `throw new IllegalArgumentException("Target sale order has zero outstanding balance.");`
- L331: `throw new IllegalArgumentException("Target purchase order has zero outstanding balance.");`

### backend/src/main/java/com/inventory/backend/service/OrganizationService.java (7)
- L44: `throw new IllegalArgumentException("Organization slug is already in use");`
- L48: `throw new IllegalArgumentException("The initial administrator username or email is already in use");`
- L100: `throw new IllegalArgumentException("Branch code is already in use for this organization");`
- L171: `throw new IllegalArgumentException("warehouseId is required");`
- L181: `throw new BusinessRuleViolationException("INVALID_SELLING_WAREHOUSE",`
- L185: `throw new BusinessRuleViolationException("INVALID_SELLING_WAREHOUSE",`
- L190: `throw new BusinessRuleViolationException("WAREHOUSE_BRANCH_MISMATCH",`

### backend/src/main/java/com/inventory/backend/service/StockMovementService.java (7)
- L133: `throw new IllegalArgumentException("Quantity must be a non-zero whole number.");`
- L136: `throw new IllegalArgumentException("Movement type is required.");`
- L225: `throw new IllegalArgumentException("Quantity must be a non-zero whole number.");`
- L242: `throw new AccessDeniedException("Warehouse is not available in the selected branch.");`
- L341: `throw new IllegalArgumentException("Stock movement not found");`
- L353: `throw new IllegalArgumentException("Movement type is required.");`
- L411: `throw new AccessDeniedException("You do not have permission to review stock movements.");`

### backend/src/main/java/com/inventory/backend/service/TaxService.java (7)
- L52: `throw new IllegalArgumentException("code, name, type, rate and effectiveFrom are required for a tax rule.");`
- L55: `throw new IllegalArgumentException("Tax rate must be between 0 and 1.");`
- L394: `throw new IllegalArgumentException("Receipt amount must be zero or greater.");`
- L429: `throw new IllegalArgumentException("A non-empty receipt file is required.");`
- L454: `throw new IllegalArgumentException("Invalid receipt file path.");`
- L508: `throw new IllegalArgumentException("Tax settlement amount must be positive.");`
- L600: `throw new IllegalStateException("No verified effective tax rule " + code + " for " + date + ".");`

### backend/src/main/java/com/inventory/backend/dto/CreateReturnRequest.java (6)
- L22: `@NotEmpty(message = "A return needs at least one line.")`
- L26: `@Size(max = 500, message = "Reason must not exceed 500 characters.")`
- L29: `@Size(max = 1000, message = "Notes must not exceed 1000 characters.")`
- L39: `@NotNull(message = "Each return line needs an itemId.")`
- L42: `@NotNull(message = "Each return line needs a quantity.")`
- L43: `@Min(value = 1, message = "Returned quantity must be at least 1.")`

### backend/src/main/java/com/inventory/backend/dto/UpdateProductRequest.java (6)
- L16: `@DecimalMin(value = "0.00", message = "purchasePrice cannot be negative")`
- L18: `@DecimalMin(value = "0.00", message = "sellingPrice cannot be negative")`
- L20: `@DecimalMin(value = "0.00", message = "minSellingPrice cannot be negative")`
- L22: `@Min(value = 0, message = "minStockLevel cannot be negative")`
- L24: `@Min(value = 0, message = "maxStockLevel cannot be negative")`
- L26: `@Min(value = 0, message = "reorderLevel cannot be negative")`

### backend/src/main/java/com/inventory/backend/controller/FinanceController.java (5)
- L48: `if (start.isAfter(end)) throw new IllegalArgumentException("from must be on or before to.");`
- L83: `throw new IllegalArgumentException("period must use YYYY-MM format.");`
- L87: `if (start.isAfter(end)) throw new IllegalArgumentException("from must be on or before to.");`
- L90: `throw new IllegalArgumentException("from and to must fall within the selected period.");`
- L231: `if (start.isAfter(end)) throw new IllegalArgumentException("from must be on or before to.");`

### backend/src/main/java/com/inventory/backend/dto/CreateSaleOrderRequest.java (5)
- L25: `@DecimalMin(value = "0.00", message = "amountReceived cannot be negative")`
- L48: `@DecimalMin(value = "0.00", message = "discount cannot be negative")`
- L52: `@DecimalMin(value = "0.00", message = "tax cannot be negative")`
- L68: `@NotNull(message = "a sale must have at least one line")`
- L70: `private List<@NotNull(message = "a sale line cannot be null") CreateSaleOrderItem> items;`

### backend/src/main/java/com/inventory/backend/dto/PayrollProfileRequest.java (5)
- L21: `@NotNull(message = "A userId is required.")`
- L24: `@NotNull(message = "A basic salary is required.")`
- L25: `@DecimalMin(value = "0.00", message = "Basic salary must not be negative.")`
- L28: `@NotNull(message = "An effective-from date is required.")`
- L33: `@Size(max = 60, message = "Bank account must not exceed 60 characters.")`

### backend/src/main/java/com/inventory/backend/dto/RecordPaymentRequest.java (5)
- L19: `@NotNull(message = "A payment amount is required.")`
- L20: `@DecimalMin(value = "0.01", message = "Payment amount must be greater than zero.")`
- L23: `@Size(max = 50, message = "Payment method must not exceed 50 characters.")`
- L26: `@Size(max = 120, message = "Reference must not exceed 120 characters.")`
- L29: `@Size(max = 1000, message = "Notes must not exceed 1000 characters.")`

### backend/src/main/java/com/inventory/backend/dto/RecordTaxSettlementRequest.java (5)
- L21: `@NotNull(message = "A settlement amount is required.")`
- L22: `@DecimalMin(value = "0.01", message = "Settlement amount must be greater than zero.")`
- L25: `@Size(max = 50, message = "Tax type must not exceed 50 characters.")`
- L28: `@Size(max = 120, message = "Reference must not exceed 120 characters.")`
- L31: `@Size(max = 50, message = "Payment method must not exceed 50 characters.")`

### backend/src/main/java/com/inventory/backend/service/WarehouseStockService.java (5)
- L133: `throw new IllegalArgumentException("A stock movement must change the quantity; 0 was given.");`
- L322: `throw new IllegalArgumentException("Warehouse has been deleted: id=" + warehouseId);`
- L401: `throw new BusinessRuleViolationException("NO_ACTIVE_WAREHOUSE",`
- L405: `throw new BusinessRuleViolationException("WAREHOUSE_REQUIRED",`
- L415: `throw new IllegalArgumentException("Warehouse is not available in the selected branch.");`

### backend/src/main/java/com/inventory/backend/dto/CalculateReceiptTaxRequest.java (4)
- L20: `@NotNull(message = "An amount is required.")`
- L21: `@DecimalMin(value = "0.00", message = "Amount must not be negative.")`
- L24: `@Size(max = 50, message = "Treatment must not exceed 50 characters.")`
- L29: `@Size(max = 120, message = "Receipt name must not exceed 120 characters.")`

### backend/src/main/java/com/inventory/backend/dto/ChatCustomerSessionRequest.java (4)
- L16: `@NotBlank(message = "An email is required")`
- L17: `@Size(max = 200, message = "An email may be at most 200 characters")`
- L19: `@NotBlank(message = "An order number is required")`
- L20: `@Size(max = 50, message = "An order number may be at most 50 characters")`

### backend/src/main/java/com/inventory/backend/dto/CreateProductRequest.java (4)
- L10: `@NotBlank(message = "SKU is required")`
- L13: `@NotBlank(message = "Name is required")`
- L17: `@NotNull(message = "Category ID is required")`
- L20: `@NotNull(message = "Selling price is required")`

### backend/src/main/java/com/inventory/backend/dto/CreateSaleOrderItem.java (4)
- L11: `@NotNull(message = "productId is required on every sale line")`
- L14: `@NotNull(message = "quantity is required on every sale line")`
- L26: `@NotNull(message = "unitPrice is required on every sale line")`
- L30: `@DecimalMin(value = "0.00", message = "discount cannot be negative")`

### backend/src/main/java/com/inventory/backend/dto/IssueCreditNoteRequest.java (4)
- L21: `@Pattern(regexp = "CUSTOMER|SUPPLIER", message = "noteType must be CUSTOMER or SUPPLIER.")`
- L32: `@NotNull(message = "A credit note amount is required.")`
- L33: `@DecimalMin(value = "0.01", message = "Credit note amount must be greater than zero.")`
- L36: `@Size(max = 500, message = "Reason must not exceed 500 characters.")`

### backend/src/main/java/com/inventory/backend/dto/PayrollPeriodRequest.java (4)
- L21: `@NotNull(message = "A year is required.")`
- L25: `@NotNull(message = "A month is required.")`
- L26: `@Min(value = 1, message = "Month must be 1-12.")`
- L27: `@Max(value = 12, message = "Month must be 1-12.")`

### backend/src/main/java/com/inventory/backend/dto/RecordRefundRequest.java (4)
- L21: `@NotNull(message = "A refund amount is required.")`
- L22: `@DecimalMin(value = "0.01", message = "Refund amount must be greater than zero.")`
- L25: `@Size(max = 50, message = "Refund method must not exceed 50 characters.")`
- L28: `@Size(max = 1000, message = "Notes must not exceed 1000 characters.")`

### backend/src/main/java/com/inventory/backend/service/ApprovalService.java (4)
- L161: `throw new AccessDeniedException("Cannot delegate approval outside your organization.");`
- L226: `throw new EntityNotFoundException("Approval request not found: " + id);`
- L236: `throw new EntityNotFoundException("Approval request not found: " + id);`
- L244: `throw new IllegalStateException("Approval request is already " + req.getStatus());`

### backend/src/main/java/com/inventory/backend/service/ProductService.java (4)
- L112: `throw new IllegalArgumentException("Barcode is required");`
- L152: `throw new IllegalArgumentException("Product with this SKU already exists");`
- L160: `throw new IllegalArgumentException("Opening quantity cannot be negative.");`
- L331: `throw new IllegalArgumentException("Product with this SKU already exists");`

### backend/src/main/java/com/inventory/backend/chapa/ChapaWebhookSignatureVerifier.java (3)
- L68: `throw new ChapaWebhookSecurityException("webhook secret is not configured");`
- L80: `throw new ChapaWebhookSecurityException("invalid webhook signature");`
- L92: `throw new ChapaWebhookSecurityException("HMAC-SHA256 unavailable", e);`

### backend/src/main/java/com/inventory/backend/chatbot/ChatbotService.java (3)
- L126: `throw new AccessDeniedException("You do not have permission to view this information.");`
- L836: `throw new AccessDeniedException("You do not have permission to view this information.");`
- L1101: `throw new IllegalStateException("SHA-256 is unavailable", e);`

### backend/src/main/java/com/inventory/backend/compliance/ComplianceAiDTO.java (3)
- L40: `@NotBlank(message = "A question is required.")`
- L41: `@Size(max = 1000, message = "Question must not exceed 1000 characters.")`
- L43: `@Pattern(regexp = "\\d{4}-\\d{2}", message = "Period must use YYYY-MM format.")`

### backend/src/main/java/com/inventory/backend/dto/ChatCustomerAskRequest.java (3)
- L16: `@NotBlank(message = "A session token is required")`
- L18: `@NotBlank(message = "A question is required")`
- L19: `@Size(max = 2000, message = "A question may be at most 2000 characters")`

### backend/src/main/java/com/inventory/backend/dto/CreatePurchaseOrderItem.java (3)
- L10: `@NotNull(message = "productId is required on every purchase line")`
- L13: `@NotNull(message = "quantity is required on every purchase line")`
- L26: `@NotNull(message = "unitCost is required on every purchase line")`

### backend/src/main/java/com/inventory/backend/dto/CreateStockMovementRequest.java (3)
- L8: `@NotNull(message = "Product ID is required")`
- L24: `@NotNull(message = "Type is required")`
- L33: `@NotNull(message = "Quantity is required")`

### backend/src/main/java/com/inventory/backend/dto/ReconcileBankRequest.java (3)
- L21: `@Size(max = 40, message = "Statement date must not exceed 40 characters.")`
- L24: `@NotNull(message = "The statement ending balance is required.")`
- L29: `@Size(max = 1000, message = "Notes must not exceed 1000 characters.")`

### backend/src/main/java/com/inventory/backend/dto/UpsertApprovalPolicyRequest.java (3)
- L20: `@Size(max = 100, message = "Permission must not exceed 100 characters.")`
- L23: `@DecimalMin(value = "0.00", message = "Threshold amount must not be negative.")`
- L26: `@Min(value = 1, message = "Required levels must be at least 1.")`

### backend/src/main/java/com/inventory/backend/service/CustomerService.java (3)
- L41: `throw new IllegalArgumentException("Invalid customerType: '" + req.getCustomerType() + "'");`
- L65: `throw new IllegalArgumentException("Invalid customerType: '" + req.getCustomerType() + "'");`
- L72: `throw new IllegalArgumentException("Invalid customer status: '" + req.getStatus() + "'");`

### backend/src/main/java/com/inventory/backend/ai/TimeSeries.java (2)
- L794: `throw new IllegalArgumentException("A forecast needs at least one observation.");`
- L797: `throw new IllegalArgumentException("The forecast horizon must be positive.");`

### backend/src/main/java/com/inventory/backend/chapa/ChapaPaymentController.java (2)
- L144: `@NotNull(message = "saleOrderId is required") Long saleOrderId,`
- L145: `@NotNull(message = "A positive amount is required") @Positive(message = "Amount must be positive")`

### backend/src/main/java/com/inventory/backend/controller/DashboardController.java (2)
- L100: `if (start.isAfter(end)) throw new IllegalArgumentException("from must be on or before to.");`
- L204: `if (start.isAfter(end)) throw new IllegalArgumentException("from must be on or before to.");`

### backend/src/main/java/com/inventory/backend/controller/TaxController.java (2)
- L38: `throw new IllegalArgumentException("period must use YYYY-MM format.");`
- L116: `throw new IllegalArgumentException("receiptDate must use YYYY-MM-DD format.");`

### backend/src/main/java/com/inventory/backend/dto/AddUserPermissionRequest.java (2)
- L17: `@NotBlank(message = "A permission is required.")`
- L18: `@Size(max = 100, message = "Permission must not exceed 100 characters.")`

### backend/src/main/java/com/inventory/backend/dto/AdminResetPasswordRequest.java (2)
- L17: `@NotBlank(message = "A temporary password is required.")`
- L18: `@Size(min = 8, max = 100, message = "Temporary password must be 8-100 characters.")`

### backend/src/main/java/com/inventory/backend/dto/AssistantAskRequest.java (2)
- L17: `@NotBlank(message = "A question is required.")`
- L18: `@Size(max = 1000, message = "Question must not exceed 1000 characters.")`

### backend/src/main/java/com/inventory/backend/dto/AuthRequest.java (2)
- L15: `@NotBlank(message = "Email or username is required")`
- L17: `@NotBlank(message = "Password is required")`

### backend/src/main/java/com/inventory/backend/dto/ChangeUserRoleRequest.java (2)
- L17: `@NotBlank(message = "A role name is required.")`
- L18: `@Size(max = 60, message = "Role name must not exceed 60 characters.")`

### backend/src/main/java/com/inventory/backend/dto/ChangeUserStatusRequest.java (2)
- L17: `@NotBlank(message = "A status is required.")`
- L18: `@Size(max = 20, message = "Status must not exceed 20 characters.")`

### backend/src/main/java/com/inventory/backend/dto/ChatAskRequest.java (2)
- L15: `@NotBlank(message = "A question is required")`
- L16: `@Size(max = 2000, message = "A question may be at most 2000 characters")`

### backend/src/main/java/com/inventory/backend/dto/CreatePurchaseOrderRequest.java (2)
- L47: `@NotNull(message = "a purchase must have at least one line")`
- L49: `private List<@NotNull(message = "a purchase line cannot be null") CreatePurchaseOrderItem> items;`

### backend/src/main/java/com/inventory/backend/dto/CrmStatusRequest.java (2)
- L17: `@NotBlank(message = "A status is required.")`
- L18: `@Size(max = 40, message = "Status must not exceed 40 characters.")`

### backend/src/main/java/com/inventory/backend/dto/DelegateApprovalRequest.java (2)
- L17: `@NotNull(message = "targetUserId is required.")`
- L20: `@Size(max = 1000, message = "Note must not exceed 1000 characters.")`

### backend/src/main/java/com/inventory/backend/dto/UpdateCustomerRequest.java (2)
- L12: `@Email(message = "email must be valid")`
- L16: `@DecimalMin(value = "0.00", message = "creditLimit cannot be negative")`

### backend/src/main/java/com/inventory/backend/ratelimit/RateLimiterService.java (2)
- L146: `throw new IllegalArgumentException("A rate-limit category is required.");`
- L159: `throw new IllegalArgumentException("A rate-limit category is required.");`

### backend/src/main/java/com/inventory/backend/security/JwtUtil.java (2)
- L120: `throw new IllegalStateException("jwt.secret is not configured");`
- L137: `throw new IllegalStateException("Unable to derive JWT signing key", e);`

### backend/src/main/java/com/inventory/backend/service/StockLedgerService.java (2)
- L209: `throw new IllegalArgumentException("A transfer must move at least one unit.");`
- L212: `throw new IllegalArgumentException("A transfer needs both a source and a destination warehouse.");`

### backend/src/main/java/com/inventory/backend/service/WarehouseService.java (2)
- L42: `throw new IllegalArgumentException("Warehouse with this name already exists");`
- L60: `throw new IllegalArgumentException("Warehouse with this name already exists");`

### backend/src/main/java/com/inventory/backend/chatbot/ToolRegistry.java (1)
- L174: `throw new SecurityException("The assistant may not use " + name + " here.");`

### backend/src/main/java/com/inventory/backend/controller/ReportController.java (1)
- L270: `default -> throw new IllegalArgumentException("Unknown report '" + report`

### backend/src/main/java/com/inventory/backend/controller/StaffController.java (1)
- L76: `throw new IllegalArgumentException("Unknown user status: " + body.getStatus());`

### backend/src/main/java/com/inventory/backend/controller/UserController.java (1)
- L91: `throw new IllegalArgumentException("Unknown user status: " + body.getStatus());`

### backend/src/main/java/com/inventory/backend/dto/ApplyCreditNoteRequest.java (1)
- L16: `@NotNull(message = "A target order id is required.")`

### backend/src/main/java/com/inventory/backend/dto/ChatConversationRequest.java (1)
- L7: `@Size(max = 120, message = "A title may be at most 120 characters")`

### backend/src/main/java/com/inventory/backend/dto/CreateCategoryRequest.java (1)
- L8: `@NotBlank(message = "Category name is required")`

### backend/src/main/java/com/inventory/backend/dto/CreateUserRequest.java (1)
- L13: `@NotBlank @Pattern(regexp = "^[+()0-9\\s-]{7,20}$", message = "must be a valid phone number")`

### backend/src/main/java/com/inventory/backend/dto/CreateWarehouseRequest.java (1)
- L8: `@NotBlank(message = "Name is required")`

### backend/src/main/java/com/inventory/backend/dto/EscalateApprovalRequest.java (1)
- L16: `@Size(max = 1000, message = "Reason must not exceed 1000 characters.")`

### backend/src/main/java/com/inventory/backend/dto/ExpenseDecisionRequest.java (1)
- L16: `@Size(max = 1000, message = "Note must not exceed 1000 characters.")`

### backend/src/main/java/com/inventory/backend/dto/PeriodCloseRequest.java (1)
- L16: `@Size(max = 1000, message = "Notes must not exceed 1000 characters.")`

### backend/src/main/java/com/inventory/backend/dto/PeriodReopenRequest.java (1)
- L16: `@Size(max = 1000, message = "Reason must not exceed 1000 characters.")`

### backend/src/main/java/com/inventory/backend/dto/ReturnDecisionRequest.java (1)
- L16: `@Size(max = 1000, message = "Note must not exceed 1000 characters.")`

### backend/src/main/java/com/inventory/backend/dto/StockMovementReviewRequest.java (1)
- L16: `@Size(max = 500, message = "Note must not exceed 500 characters.")`

### backend/src/main/java/com/inventory/backend/dto/StrictMakerCheckerRequest.java (1)
- L16: `@NotNull(message = "strictMakerChecker is required.")`

### backend/src/main/java/com/inventory/backend/dto/UpdateUserPermissionsRequest.java (1)
- L18: `@NotNull(message = "A permissions list is required (may be empty).")`

### backend/src/main/java/com/inventory/backend/dto/UpdateUserRequest.java (1)
- L14: `@Pattern(regexp = "^[+()0-9\\s-]{7,20}$", message = "must be a valid phone number")`

### backend/src/main/java/com/inventory/backend/security/CustomUserDetailsService.java (1)
- L41: `throw new UsernameNotFoundException("No user found for identifier: " + identifier);`

### backend/src/main/java/com/inventory/backend/security/RoleGrantPolicy.java (1)
- L34: `throw new IllegalArgumentException("Role is required.");`

### backend/src/main/java/com/inventory/backend/service/ExportService.java (1)
- L159: `throw new IllegalStateException("Could not render the PDF export: " + e.getMessage(), e);`

### backend/src/main/java/com/inventory/backend/service/SupplierService.java (1)
- L58: `throw new IllegalArgumentException("Invalid supplier status: '" + req.getStatus() + "'");`

### backend/src/main/java/com/inventory/backend/tenant/TenantContext.java (1)
- L27: `throw new IllegalArgumentException("Tenant ID must not be blank");`

