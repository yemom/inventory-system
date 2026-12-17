# StockFlow — Domain Models

**Date:** 2026-12-16  
This document summarizes the principal domain aggregates. The JPA entities in `backend/src/main/java/com/inventory/backend/model` are the implementation source of truth.

---

## 1. Identity & Organization

```text
Organization (tenant registry)
  └─ Branch (defaultSellingWarehouse, active)
       └─ Warehouse (location, active)
User ──belongs to──> Role ──has──> Permission[]
User ──assigned to──> Branch     UserPermissionOverride[]
```

- `User`: account identity, status (`ACTIVE`, `INACTIVE`, `SUSPENDED`), soft delete, tenant.
- `Role` / `Permission`: platform-global catalogue; `RoleGrantPolicy` prevents privilege escalation.
- `Branch`: tenant-owned; validated by `BranchFilter` against `X-Branch-Id`.

## 2. Inventory

```text
Product (sku, barcode, prices, min/reorder levels, unit)
  ├─ Category (hierarchical)
  └─ WarehouseStock (product, warehouse, quantity, averageCost)  ← locked for update
StockMovement (product, warehouse, destinationWarehouse, type, signed quantity,
               unitCost, movementGroup, status PENDING|APPROVED|REJECTED,
               createdBy, approvedBy)
StockReservation (saleOrder, saleOrderItem, product, warehouse,
                   quantity, status ACTIVE|CONSUMED|RELEASED|EXPIRED,
                   expiresAt, releaseReason)
StockLot (batch/expiry support)
```

Invariants: `warehouse_stock.quantity >= 0`; one balance row per `(product, warehouse)`; a movement is immutable once approved; a transfer writes two legs with one group.

## 3. Sales

```text
SaleOrder (orderNumber, customer, branch, warehouse, totals, tax, discount,
           status, paymentStatus, paymentMethod, idempotencyKey,
           voidStatus/voidReason/…, refundStatus/refundReason/…)
  └─ SaleOrderItem (product, quantity, unitPrice, discount, subtotal, unitCost snapshot,
                    quantityReturned)
Payment (direction IN|OUT, partyType, customer/supplier, saleOrder/purchaseOrder,
         amount, method, status PENDING|COMPLETED|FAILED|REVERSED, journalSynced)
```

Rules: totals recomputed server-side; stock deducted under lock; sale immutable after creation (void/refund via approval).

## 4. Purchasing

```text
Supplier → PurchaseOrder (status, paymentStatus, amountPaid)
             └─ PurchaseOrderItem (quantity, quantityReceived, quantityReturned, unitCost)
SupplierInvoice, SupplierQuotation, PurchaseRequisition, Rfq
```

Goods receipt increments stock and `quantityReceived`; over-receipt is refused.

## 5. Returns

```text
ReturnOrder (returnNumber, returnType SALES_RETURN|PURCHASE_RETURN,
             status PENDING|APPROVED|REJECTED, financialSettled)
  └─ ReturnOrderItem (product, saleOrderItem/purchaseOrderItem, quantity, unitPrice, unitCost)
```

Stock and financial reversal happen on approval only.

## 6. Finance & Accounting

```text
Expense (status PENDING|APPROVED|REJECTED, approvedBy)
ChartOfAccount → JournalEntry (status, period) → JournalLine (account, debit, credit)
AccountingPeriod (code, status OPEN|CLOSED)
CreditNote, BankAccount → BankTransaction → BankReconciliation
```

Invariant: sum(debits) = sum(credits) per posted entry; posted entries immutable; closed periods reject postings.

## 7. Payments (Chapa)

```text
ChapaTransaction (@TenantId, txRef unique, status PENDING|COMPLETED|FAILED|CANCELLED|EXPIRED|UNKNOWN,
                  amount, currency, checkoutUrl, initAmountSnapshot, idempotencyKey,
                  reservationExpiresAt, paymentId unique, webhookStatus, @Version)
ChapaRefund (@TenantId, chapaTransactionId, paymentId, idempotencyKey, status, @Version)
ChapaWebhookEvent (eventKey unique, processingStatus, sanitized summary)
```

State machine: `PENDING → COMPLETED | FAILED | CANCELLED | EXPIRED | UNKNOWN`, with legal-transition checks and late-payment reconciliation.

## 8. ERP Extensions

HR (`Employee`, attendance, leave, contract, payroll profile/period/item), CRM (`Lead`, `Opportunity`, `Quotation`, `Commission`), Manufacturing (`Bom`, `ProductionOrder`), Tax (`TaxRule`, `TaxReceipt`), Chatbot (`ChatConversation`, `ChatMessage`, `ChatCustomerSession`), AI (`AiModelVersion`, `AiQueryLog`).

## 9. Cross-Cutting Base Types

- `TenantScopedEntity` (`@TenantId tenantId`) — 66/70 entities.
- `@Version` optimistic locking on `Product`, `SaleOrder`, `PurchaseOrder`, `ProductionOrder`, `ApprovalRequest`, `ChapaTransaction`, `ChapaRefund`, `StockReservation`.
- `@CreationTimestamp` / `@UpdateTimestamp` audit columns.
