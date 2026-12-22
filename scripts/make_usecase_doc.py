from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile
from xml.sax.saxutils import escape


ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "docs" / "StockFlow_Use_Case_Deep_Dive.docx"
blocks = []


def run(text, bold=False, font=None, size=10, color=None, italic=False):
    props = []
    if bold:
        props.append("<w:b/>")
    if italic:
        props.append("<w:i/>")
    if font:
        props.append(f'<w:rFonts w:ascii="{font}" w:hAnsi="{font}"/>')
    if size:
        props.append(f'<w:sz w:val="{int(size * 2)}"/><w:szCs w:val="{int(size * 2)}"/>')
    if color:
        props.append(f'<w:color w:val="{color}"/>')
    rpr = f'<w:rPr>{"".join(props)}</w:rPr>' if props else ""
    return f'<w:r>{rpr}<w:t xml:space="preserve">{escape(str(text))}</w:t></w:r>'


def p(text="", style="Normal", bold=False, size=10, color=None, italic=False,
      font=None, before=0, after=90, align=None):
    props = [f'<w:pStyle w:val="{style}"/>',
             f'<w:spacing w:before="{before}" w:after="{after}" w:line="260" w:lineRule="auto"/>']
    if align:
        props.append(f'<w:jc w:val="{align}"/>')
    blocks.append(f'<w:p><w:pPr>{"".join(props)}</w:pPr>'
                  f'{run(text, bold, font, size, color, italic)}</w:p>')


def h(text, level=1):
    p(text, f"Heading{level}", before=230 if level == 1 else 140,
      after=90, color="183B5B" if level == 1 else "2E75A3")


def bullet(text):
    p("- " + text, after=60)


def code(text):
    for line in text.splitlines():
        pp = ('<w:spacing w:after="0" w:line="220" w:lineRule="auto"/>'
              '<w:shd w:fill="F1F4F8"/><w:ind w:left="100" w:right="100"/>')
        blocks.append(f'<w:p><w:pPr>{pp}</w:pPr>'
                      f'{run(line or " ", font="Consolas", size=7.5, color="23344D")}</w:p>')
    p("", after=70)


def table(headers, rows, widths=None):
    widths = widths or [9360 // len(headers)] * len(headers)

    def cell(text, i, header=False):
        fill = "DCE6F1" if header else "FFFFFF"
        return (f'<w:tc><w:tcPr><w:tcW w:w="{widths[i]}" w:type="dxa"/>'
                f'<w:shd w:fill="{fill}"/><w:vAlign w:val="center"/></w:tcPr>'
                f'<w:p><w:pPr><w:spacing w:after="45" w:line="230" w:lineRule="auto"/>'
                f'</w:pPr>{run(text, bold=header, size=9)}</w:p></w:tc>')

    pr = ('<w:tblPr><w:tblW w:w="9360" w:type="dxa"/><w:tblLayout w:type="fixed"/>'
          '<w:tblBorders><w:top w:val="single" w:sz="5" w:color="A6B6C8"/>'
          '<w:left w:val="single" w:sz="5" w:color="A6B6C8"/>'
          '<w:bottom w:val="single" w:sz="5" w:color="A6B6C8"/>'
          '<w:right w:val="single" w:sz="5" w:color="A6B6C8"/>'
          '<w:insideH w:val="single" w:sz="4" w:color="D2DCE6"/>'
          '<w:insideV w:val="single" w:sz="4" w:color="D2DCE6"/>'
          '</w:tblBorders></w:tblPr>')
    grid = '<w:tblGrid>' + "".join(f'<w:gridCol w:w="{x}"/>' for x in widths) + '</w:tblGrid>'
    trs = ['<w:tr>' + ''.join(cell(x, i, True) for i, x in enumerate(headers)) + '</w:tr>']
    for row in rows:
        trs.append('<w:tr>' + ''.join(cell(x, i) for i, x in enumerate(row)) + '</w:tr>')
    blocks.append('<w:tbl>' + pr + grid + ''.join(trs) + '</w:tbl>')
    p("", after=50)


def pagebreak():
    blocks.append('<w:p><w:r><w:br w:type="page"/></w:r></w:p>')


def uc(code_id, title, actors, trigger, pre, steps, exceptions, result, rules, refs):
    h(f"{code_id} - {title}", 2)
    table(["Use-case detail", "Description"], [
        ("Actors", actors), ("Goal / trigger", trigger), ("Preconditions", pre)
    ], [2100, 7260])
    p("Main success path", bold=True, after=35)
    for i, step in enumerate(steps, 1):
        p(f"{i}. {step}", after=45)
    p("Alternatives and exceptions", bold=True, before=55, after=25)
    for item in exceptions:
        bullet(item)
    p("Outcome and safeguards", bold=True, before=50, after=25)
    p(result + " " + rules)
    p("Evidence: " + refs, size=8.5, color="52657A", italic=True, after=130)


def sequence(title, participants, messages, note=""):
    h(title, 2)
    p("Participants: " + participants, size=9)
    p("Ordered messages (read from top to bottom):", bold=True, after=35)
    code("\n".join(f"{i:02d}. {message}" for i, message in enumerate(messages, 1)))
    if note:
        p("Note: " + note, size=9, color="52657A", italic=True, after=120)


p("STOCKFLOW", "Title", bold=True, size=30, color="183B5B", before=1100,
  after=100, align="center")
p("Use-Case Deep Dive", "Subtitle", size=22, color="2E75A3", after=130, align="center")
p("Role-based workflows, OOP class sketch, entity relationships and "
  "boundary-controller-control-entity-database sequence diagrams",
  size=12, color="52657A", after=450, align="center")
p("Repository-grounded analysis | yemom/inventory-system | 17 December 2026",
  size=10, color="52657A", after=450, align="center")
p("A clear guide to what each person can do, what StockFlow records behind the scenes, "
  "and where the safeguards intentionally require a second person.",
  size=11, italic=True, color="263746", align="center")
pagebreak()

h("How to use this document")
p("This is an implementation-grounded explanation of StockFlow, not a claim that every "
  "capability described in an older project document is available to every role. It brings "
  "together the checked-out Java controllers, services, entities, role policy, persistence "
  "mappings and project SRS. The diagrams are compact conceptual sketches, not full database "
  "DDL or a field-by-field class reference.")
for x in [
    "Start with the correction below if you expect a Warehouse Manager to self-register.",
    "Use the role guide to see who can initiate a request and who is allowed to approve it.",
    "Use the use-case catalogue for preconditions, normal paths, exceptions and outcomes.",
    "Use the sequence sketches to trace boundary -> controller -> control/service -> entity -> database.",
    "Treat checked-out source as the authority where older repository prose conflicts."
]:
    bullet(x)

h("Important correction to the example workflow")
p("The business story is sensible, but the code deliberately does not implement "
  "\"Manager self-registers, chooses Manager, then assigns elevated roles.\" Public "
  "registration always creates a CASHIER and ignores a role in the request. A platform "
  "Super Admin provisions an organization, its Main Branch, selling warehouse, default "
  "warehouse link, General category and initial tenant SUPER_ADMIN. That administrator can "
  "then create a Manager. The Manager can create only roles allowed by the role-grant policy.")
p("A Manager can sign in, create eligible staff, add categories and products, and proceed "
  "with stock workflows. Clicking Log out clears the browser-side token/user state and cached "
  "queries; there is no server logout endpoint or server-side JWT revocation. An already "
  "issued, unexpired token is not revoked simply by clicking Log out.", bold=True)
p("The current checked-out RolePermissionCatalog contains HR and MANUFACTURING and grants "
  "ACCOUNTANT assignment to SUPER_ADMIN. Older docs/comments say the Accountant is not "
  "assignable and omit the two newer roles. This document distinguishes current enforcement "
  "data from stale commentary. The working tree includes uncommitted changes to that catalogue "
  "and its tests.")

h("At a glance")
table(["Question", "Answer from the repository"], [
    ("What is StockFlow?", "A multi-tenant modular business platform for inventory, POS, purchasing, "
                           "payments, accounting, tax, HR/payroll, CRM, manufacturing and analytics."),
    ("Who enforces access?", "The backend, through controller permission annotations and service checks. "
                             "Frontend hiding is only a usability aid."),
    ("Where is business logic?", "Controllers receive HTTP requests; services coordinate rules and "
                                 "transactions; entities hold domain state; repositories persist it."),
    ("What changes stock?", "An auditable StockMovement plus warehouse-specific balance updates. "
                            "Counts and adjustments wait for approval."),
    ("What proves Chapa payment?", "Server-to-server provider verification with matching reference, "
                                  "amount, currency and legal state; not a redirect alone."),
    ("What is the tenant boundary?", "Tenant is resolved from the authenticated user; branch context "
                                     "is validated against the tenant and user's access.")
], [2500, 6860])

h("1. Evidence, scope and interpretation")
p("The analysis is based on the checked-out repository at the stated date. Primary evidence "
  "is backend Java code, entity mappings, authorization rules and Flyway migrations. Existing "
  "docs are useful cross-checks, but do not override implementation when they disagree. The "
  "system is a modular monolith: browser UI -> REST controllers -> application services -> "
  "domain entities/repositories -> PostgreSQL, with optional external integrations.")
for x in [
    "API base is /api/v1; protected requests use bearer JWT authentication.",
    "PostgreSQL schema is Flyway-managed; tenant-owned data is tenant-scoped.",
    "The backend owns money calculations, stock checks, authorization and workflow state.",
    "The SRS identifies external dependencies/limitations; this document does not claim tax certification or live provider verification."
]:
    bullet(x)

h("2. Users, roles and permission boundaries")
p("Effective user access is ordinarily the role's permissions, minus per-user revocations, "
  "plus explicit grants. That result is still subject to the backend's endpoint and service "
  "checks. Staff roles and the customer chatbot path are separate.")
table(["Actor / role", "Typical work", "Important boundary in current source"], [
    ("SUPER_ADMIN", "Provision an organization and initial administrator; broad administration.",
     "Dynamically resolves to all permissions. Cannot grant SUPER_ADMIN from staff management."),
    ("MANAGER", "Catalogue, stock, sales, procurement, staff, reports and business operations.",
     "Can grant Supervisor, Cashier, Inventory Staff, HR and Manufacturing. Cannot grant Manager, "
     "Super Admin or Accountant. No baseline SYSTEM_SETTINGS_MANAGE."),
    ("SUPERVISOR", "Operational oversight; approve eligible stock adjustments/counts and cashier "
                   "void/refund requests; review sales and stock reports.",
     "Read-only catalogue; no price/deactivation changes, staff mutations, P&L or inventory valuation."),
    ("CASHIER", "POS sales, customer lookup/update and own-sale history; request a void/refund.",
     "Cannot approve void/refund. Sales visibility is own-only absent reporting grant; no financial reports."),
    ("INVENTORY_STAFF", "Receive goods, transfer stock, count, record damage/expiry, request adjustments.",
     "Adjustment/count leaves on-hand unchanged until approved. Cannot sell or change catalogue prices."),
    ("ACCOUNTANT", "Finance, journals, tax, payroll, bank reconciliation and reports.",
     "Current assignability map lets SUPER_ADMIN assign this role; Manager cannot. Older docs/comments conflict."),
    ("HR", "Workforce records and payroll preparation.",
     "Current role has STAFF_CREATE/UPDATE and payroll rights, but role-grant policy only lets "
     "SUPER_ADMIN/MANAGER assign roles; staff onboarding with role assignment may be denied."),
    ("MANUFACTURING", "BOMs and production using inventory movements.",
     "No sales or financial reports; manufacturing endpoints use inventory permissions."),
    ("STOREKEEPER (legacy)", "Existing stockroom accounts operate as Inventory Staff.",
     "Deprecated alias, not a new assignable role."),
    ("Customer", "Customer-facing chatbot session and support question.",
     "Not a staff role or staff login; session token scopes access.")
], [1750, 3400, 4210])
h("Current role-grant map", 2)
table(["Assigning actor", "Allowed target roles", "Not allowed"], [
    ("SUPER_ADMIN", "MANAGER, SUPERVISOR, CASHIER, INVENTORY_STAFF, ACCOUNTANT, HR, MANUFACTURING",
     "SUPER_ADMIN"),
    ("MANAGER", "SUPERVISOR, CASHIER, INVENTORY_STAFF, HR, MANUFACTURING",
     "MANAGER, SUPER_ADMIN, ACCOUNTANT"),
    ("Any other staff role", "None via RoleGrantPolicy", "Any new staff role")
], [1750, 4800, 2810])
p("The map above follows the checked-out ASSIGNABLE_ROLES data. RoleGrantPolicy enforces "
  "it on writes. A role dropdown is not a security boundary.", size=9, color="52657A", italic=True)

h("3. Shared system objects and business language")
table(["Term", "Meaning in day-to-day work"], [
    ("Organization / tenant", "One business's isolated data space. Tenant identity comes from the authenticated principal."),
    ("Branch", "Business location with active state and a default selling warehouse."),
    ("Warehouse", "Physical/logical inventory location; active does not necessarily mean sellable."),
    ("Category / product", "Hierarchical product grouping and an item identified by SKU/barcode, prices, unit and thresholds."),
    ("WarehouseStock", "Balance for one product in one warehouse; key is the product/warehouse pair."),
    ("StockMovement", "Ledger explanation for each receipt, sale, transfer, return, adjustment, count or production."),
    ("Maker-checker", "A requester does not approve their own consequential request where separation is required."),
    ("Pending payment", "Not cash received. Only a completed/verified payment counts as actual money movement."),
    ("Journal entry", "Balanced debit/credit representation; posted entries are corrected through reversal.")
], [2250, 7110])

h("4. Detailed use-case catalogue")
p("The normal path describes the intended user outcome; exception flows explain where the "
  "backend refuses a request. Permission names refer to backend authorities. An explicit "
  "per-user override may change a role baseline, but does not bypass service-level invariants.")

uc("UC-01", "Provision an organization and its first administrator",
   "Platform Super Admin; organization owner supplies initial details",
   "A new business needs a separate, ready-to-use tenant.",
   "Authenticated platform Super Admin; slug, initial administrator credentials and required details are valid.",
   ["Submit organization details and initial administrator identity.",
    "OrganizationService checks for duplicate slug and initial username/email.",
    "In one transaction, create tenant/organization, Main Branch and a selling warehouse.",
    "Link that warehouse as the branch's default selling warehouse and seed General category.",
    "Insert the initial tenant user with SUPER_ADMIN role and encoded password.",
    "Return tenant/branch identifiers and initial administrator reference."],
   ["Duplicate slug or identity stops the operation; the transaction must not leave a partial tenant.",
    "Later branch creation/default-warehouse configuration requires SYSTEM_SETTINGS_MANAGE."],
   "The tenant starts with an administrator, branch, eligible warehouse, default selling context and General category.",
   "SUPER_ADMIN comes from provisioning, never from ordinary staff role assignment.",
   "OrganizationController/OrganizationService; Organization, Branch, Warehouse, User; SRS 3.2")

uc("UC-02", "Self-register and sign in",
   "Prospective Cashier; all staff users",
   "A person needs a valid authenticated session.",
   "Signup data validates and identity is unused; for login, account is active and credentials are valid.",
   ["Prospective user submits the public registration form.",
    "The backend checks email/username uniqueness and fixes the new role as CASHIER.",
    "UserService hashes the password and creates a reset-required account.",
    "Registration authenticates the new user and returns a JWT, profile and permissions.",
    "Existing staff submit username/email and password to /auth/login.",
    "The system checks account status, updates lastLoginAt, audits the event and returns the signed JWT."],
   ["Duplicate identity returns conflict; invalid credentials return 401 and are audited.",
    "Inactive, suspended, locked or deleted users cannot use their account.",
    "Invalid registration is rejected; caller cannot request a higher role."],
   "The self-registrant is a Cashier; existing staff receive role permissions plus allowed user overrides.",
   "There is no server logout endpoint or JWT revocation; frontend logout clears local state/cache only.",
   "AuthController, UserService.registerSelfServiceUser, User/UserStatus, JwtUtil; frontend AuthProvider; SRS 3.1")

uc("UC-03", "Onboard staff and assign a role",
   "Super Admin or Manager; HR can initiate workforce data changes but is constrained by role-grant policy",
   "A business needs named, accountable staff accounts with least privilege.",
   "Actor has staff create/update permission; identity is unique; actor may grant and manage the requested role.",
   ["Administrator opens staff management and selects an allowed role.",
    "Enter identity/contact and optional employee, branch, warehouse and job details.",
    "Backend verifies actor role and target role with RoleGrantPolicy.",
    "Backend checks duplicate identifiers, hashes password, saves a reset-required account and audits creation.",
    "Authorized staff can update details/status, reset password, change an allowed role or soft-delete.",
    "Role change rechecks policy and clears old permission overrides when the role changes."],
   ["Manager cannot create/promote Manager or Super Admin.",
    "A forged role in the request is denied even when the UI hides it.",
    "HR has STAFF_CREATE in current source, but RoleGrantPolicy grants roles only to Super Admin/Manager; role-based onboarding can fail.",
    "Super Admin targets and self-management through staff screens are blocked."],
   "A staff account and role are persisted and attributable; removal is soft-delete, preserving audit history.",
   "Current code lets Super Admin assign Accountant, contrary to old comments/docs; Manager cannot.",
   "UserController/StaffController, UserService, RoleGrantPolicy, RolePermissionCatalog, User, AuditLog")

uc("UC-04", "Create a category and catalogue item",
   "Manager or Super Admin creates; Supervisor/Cashier/Inventory Staff read",
   "The team needs a searchable, consistently classified catalogue.",
   "Actor has CATEGORY_MANAGE / PRODUCT_CREATE; values and optional parent category validate.",
   ["Create a root category or child category.",
    "Create a product with name, tenant-unique SKU, optional barcode, unit, category and prices.",
    "Set min/reorder thresholds and other supported product attributes.",
    "Backend validates values and persists an active product.",
    "If opening quantity is supplied through the product workflow, record it as an opening movement.",
    "Future price changes require PRICE_CHANGE_APPROVE; deactivate through the authorized product lifecycle."],
   ["Duplicate tenant SKU, invalid values or unknown category are rejected.",
    "Read-only roles cannot create, reprice or deactivate products."],
   "The item can be found by name/SKU/barcode and can have balances in one or more warehouses.",
   "Product-level total is a compatibility aggregate; WarehouseStock is the location-level balance.",
   "CategoryController/CategoryService, ProductController/ProductService; Category, Product, StockLedgerService; SRS 3.4")

uc("UC-05", "Receive, transfer and count stock",
   "Inventory Staff or Manager (receive/transfer/count); Supervisor/Manager (approve)",
   "Goods or physical counts need to update the right warehouse without losing history.",
   "Actor has the required inventory authority; product and warehouses are active and in the same tenant.",
   ["For a receipt, enter product, quantity, destination warehouse, reference and reason.",
    "For a transfer, name source and destination; the service creates two linked ledger legs atomically.",
    "For an adjustment/count, submit observed difference and explanation.",
    "The system writes ADJUSTMENT/STOCK_COUNT as PENDING; quantity remains unchanged.",
    "Authorized reviewer inspects pending queue and approves/rejects with note.",
    "Approval rechecks state, locks balance, applies once and records reviewer/time; rejection changes no balance."],
   ["Insufficient stock blocks withdrawal/transfer; invalid location or duplicate movement is refused.",
    "Unauthorized self-approval and second approval are refused.",
    "Negative stock is not permitted."],
   "Warehouse balance, movement history and decision evidence remain consistent.",
   "IN/RECEIVE and TRANSFER can apply immediately; ADJUSTMENT and STOCK_COUNT require approval unless submitter already has approval rights.",
   "StockMovementController/Service, StockLedgerService, WarehouseStockService; StockMovement/WarehouseStock; SRS 3.5")

uc("UC-06", "Complete a POS sale",
   "Cashier and customer; Supervisor/Manager for later approval",
   "A cashier needs to sell goods and provide an accurate receipt.",
   "Cashier has SALE_CREATE; branch is active and has valid default selling warehouse; products are active and available.",
   ["POS requests selling context from the backend.",
    "Cashier searches/scans products and builds a cart.",
    "Server recalculates prices, discounts, tax and total and enforces discount limits.",
    "Server locks warehouse stock rows and checks availability.",
    "For immediate/manual payment, persist SaleOrder and line snapshots, deduct stock and write SALE movement.",
    "Record payment state, synchronize accounting and return a receipt from persisted data."],
   ["Missing/invalid selling context returns a structured conflict.",
    "Insufficient stock, invalid item, stale tax, invalid idempotency key or excessive discount rejects without duplicate effects.",
    "Walk-in customers do not create duplicate customer records."],
   "Sale, items, branch/warehouse, actor, stock movement, payment and receipt are linked.",
   "Client totals are not trusted. Cashier sales are own-only unless a reporting authority widens access.",
   "SaleOrderController, POSContextService, SaleOrderService; SaleOrder/SaleOrderItem, WarehouseStock, Payment; SRS 3.6")

uc("UC-07", "Take payment through Chapa",
   "Cashier, customer and Chapa provider; webhook/callback processor",
   "Customer wants hosted online checkout while stock is protected.",
   "Chapa configuration is enabled; sale context and stock are valid; provider is reachable.",
   ["Cashier submits a cart with CHAPA payment method.",
    "Backend creates pending sale and expiring stock reservation.",
    "Create pending transaction with server-generated unique tx_ref; return hosted URL.",
    "Customer completes checkout at Chapa.",
    "On callback/webhook/manual verify, server verifies provider-side status and matches reference, amount, currency and mode.",
    "Consume reservation, deduct stock, record payment/accounting exactly once and audit settlement."],
   ["Failed/cancelled/expired checkout releases reservation.",
    "Duplicate webhook is idempotent.",
    "Late verified payment is reconciled; if stock cannot safely be re-reserved, flag for review instead of creating negative stock.",
    "Browser redirect/webhook body alone is not proof."],
   "Either verified payment settles once, or reservation releases and payment remains unpaid/cancelled as appropriate.",
   "No database lock is held during outbound Chapa call; secrets remain server-side.",
   "ChapaPaymentController/Service, ChapaTransaction, StockReservation, WebhookEvent, Payment; docs/payments-chapa.md; SRS 3.7")

uc("UC-08", "Request and approve a sale void or refund",
   "Cashier requests; Supervisor or Manager approves/rejects",
   "A completed sale needs a controlled correction or customer refund.",
   "Sale exists and is visible to requester; request and approval permissions are present; approver is a separate actor.",
   ["Cashier submits a reasoned request.",
    "System records PENDING state, requester and timestamp; stock/money remain unchanged.",
    "Supervisor/Manager reviews the approval queue.",
    "Reviewer rejects with note or approves.",
    "Approval rechecks state under lock, reverses stock/financial effects once and records reviewer/time."],
   ["Cashier cannot approve; repeated approval is refused.",
    "Ineligible sale is rejected and rejection leaves original effects intact.",
    "External Chapa refund follows its own provider lifecycle."],
   "Approved reversal is auditable and names both requester and approver; rejected request leaves original sale intact.",
   "SALE_VOID_REQUEST/APPROVE and SALE_REFUND_REQUEST/APPROVE are separate authorities; pending is not reversed.",
   "SaleOrderController/Service, ApprovalService, SaleOrder, Payment, StockMovement; SRS 3.6 and 3.9")

uc("UC-09", "Create, approve and receive a purchase order",
   "Manager/buyer creates; independent checker approves; Inventory Staff/Manager receives",
   "Goods need to be ordered, then added to stock only when delivered.",
   "Supplier and warehouse exist; actor has procurement authority; line quantities/prices validate.",
   ["Maker creates order with supplier, lines, costs, tax/discount and warehouse.",
    "Order stays draft/pending; stock does not change.",
    "Different authorized checker approves; maker-checker policy is applied.",
    "Receiver submits full or partial quantities.",
    "Service locks/rechecks order state and validates received amount against remaining approved quantity.",
    "Post receipt movement(s), update received quantities/status, record receiver and synchronize accounting."],
   ["Reject/cancel leaves stock unchanged.",
    "Receive is denied for draft, pending, rejected, cancelled, returned or already-received order and for over-quantity.",
    "Received order cannot be cancelled; use purchase return.",
    "Receive retries use idempotency to avoid double movement/posting."],
   "Order moves through ORDERED/PARTIALLY_RECEIVED/RECEIVED; stock reflects delivered quantity; payable is separate.",
   "Approver and receiver evidence are distinct and never overwritten.",
   "PurchaseOrderController/Service, PurchaseOrder/PurchaseOrderItem, Supplier, StockMovement; SRS 3.8 and UC-04")

uc("UC-10", "Return goods against a sale or purchase",
   "Authorized staff requests; Manager/authorized return approver reviews",
   "A business needs to reverse goods or balances with traceability.",
   "Original order exists; lines do not exceed remaining quantities; actor has return permissions.",
   ["Create return linked to original order, party, items, reason and warehouse.",
    "Persist a PENDING return; do not touch stock or balances yet.",
    "Approver reviews quantity and evidence.",
    "Approve: write return movements and financial reversal/credit exactly once.",
    "Reject: record reviewer/note without stock or balance change."],
   ["Over-return or invalid original reference is refused.",
    "Current Supervisor baseline has void/refund and stock approval but not generic RETURN_APPROVE; use Manager/Super Admin or explicit grant."],
   "Approved return reconciles goods and source balance; rejected return leaves original effects intact.",
   "Return is its own document, not a generic adjustment; pending return has no physical or financial effect.",
   "ReturnController/Service, ReturnOrder/ReturnOrderItem, SaleOrderItem/PurchaseOrderItem; SRS 3.9")

uc("UC-11", "Record expenses, payments and bank activity",
   "Manager or Accountant; Manager/Accountant approves expenses",
   "The business needs dependable cash, payable and expense records.",
   "Actor has relevant permissions; source document exists for document-related payment; amount/date validate.",
   ["Record expense with category, amount, date and description; it starts PENDING.",
    "Manager/Accountant approves or rejects with a note.",
    "Only approved expense enters finance summaries.",
    "Record payment against existing sale/purchase; server derives party/direction/state.",
    "Record bank activity and reconcile to ledger when authorized."],
   ["Pending/failed payment is not reported as cash.",
    "Payment above outstanding is refused; rejected expense is excluded.",
    "Bank transfer requires manual verification; unreconciled lines remain visible."],
   "Completed payment updates paid/outstanding and accounting; approved expense is reportable and auditable.",
   "Only COMPLETED is money moved; bank payments are not auto-verified by an external bank integration.",
   "ExpenseController, PaymentController, BankController; Expense/Payment/BankTransaction; SRS 3.7 and 3.10")

uc("UC-12", "Maintain accounting records and close a period",
   "Accountant; Manager for permitted operational/financial reports",
   "Finance staff need balanced reports and controlled month-end close.",
   "Actor has accounting permissions; accounts/period configured; entry lines and dates valid.",
   ["Synchronize sales, purchases, payments, returns, expenses and payroll idempotently.",
    "Create manual journal; validate debit/credit equality.",
    "Post the journal if the accounting period is open.",
    "Review general ledger, trial balance, P&L, balance sheet, AR/AP and reconciliation.",
    "Close the period under ACCOUNTING_PERIOD_CLOSE; record actor/time.",
    "Correct a posted entry with reversal, not in-place editing."],
   ["Unbalanced entry is refused; closed period blocks postings.",
    "Reopen requires authority and audit; duplicate sync cannot create a duplicate journal."],
   "Reports reconcile operations to double-entry ledger; closed period protects historical figures.",
   "Posted entries are immutable; debits equal credits; tax is liability rather than revenue.",
   "AccountingController/AccountingService, Account, JournalEntry/Line, AccountingPeriod; SRS 3.11")

uc("UC-13", "Configure tax rules, calculate and settle tax",
   "Accountant; Manager or authorized operator for allowed tax tasks",
   "The business needs period tax views and supporting receipts.",
   "Actor has tax view/manage authority; effective-dated rule data is valid.",
   ["Create/update effective-dated tax rule with source and notes.",
    "Authorized reviewer verifies the rule before workflows needing verified rates.",
    "Review tax summary and contributing transactions.",
    "Calculate receipt-tax preview and upload allowed tax receipt file.",
    "Record settlement and post it through accounting."],
   ["Unverified rule cannot satisfy workflows requiring verified status.",
    "Invalid upload or unauthorized deletion is denied.",
    "System does not perform statutory filing/certification."],
   "Tax transactions, receipts and settlements are retained and linked to accounting where applicable.",
   "Rates are configurable; Ethiopian tax/payroll rules require professional review.",
   "TaxController/TaxService, TaxRule, TaxReceipt; SRS 3.12; TAX_RULE_VALIDATION.md")

uc("UC-14", "Manage workforce records and leave",
   "HR or authorized Manager; workforce members are recorded subjects",
   "The business needs attendance, leave and contract records.",
   "Actor has staff/HR endpoint permission; staff identity exists; dates/details validate.",
   ["Review workforce and attendance records.",
    "Record attendance or a leave request.",
    "Authorized manager/reviewer approves or rejects leave with decision.",
    "Create/update employment contract or terminate with effective date.",
    "Manage staff account status separately from HR record status."],
   ["Unknown staff or invalid dates are rejected.",
    "HR STAFF_CREATE does not bypass RoleGrantPolicy for creating a role-bearing login; see implementation caveat."],
   "Attendance, leave decision and contract lifecycle are recorded for permitted HR/payroll use.",
   "HR is present in current catalogue; role provisioning is still bounded by role-grant policy.",
   "HrController/HrService, HrAttendanceRecord, HrLeaveRequest, HrEmploymentContract; SRS 3.13")

uc("UC-15", "Prepare, finalize and pay payroll",
   "HR, Accountant or Manager with payroll authority",
   "Payroll needs repeatable calculations and controlled disbursement.",
   "Payroll profiles and effective tax/pension rules exist; actor has payroll permissions.",
   ["Maintain profile with salary, eligibility and masked bank details.",
    "Open payroll period.",
    "Calculate payroll items using configured verified rules.",
    "Review period totals and payslips.",
    "Authorized user finalizes, records payment and synchronizes accounting."],
   ["Missing/unverified required statutory rule blocks finalization.",
    "Duplicate finalize/pay is handled idempotently; profile/period errors are corrected first."],
   "Payroll items, payslips, payments and journal entries are tied to the period and staff.",
   "Tax and pension rates require professional review before live payroll.",
   "PayrollController/PayrollService, PayrollProfile/Period/Item, TaxRule, AccountingService; SRS 3.13")

uc("UC-16", "Track a lead through a customer quotation",
   "Manager or permitted CRM operator",
   "Sales staff need to turn a potential customer into a quoted opportunity.",
   "Lead/contact data validates; actor has applicable CRM endpoint authority.",
   ["Record a lead and move through supported status values.",
    "Convert qualified lead to opportunity.",
    "Create quotation and progress through supported statuses.",
    "Convert accepted quotation through the implemented sale path.",
    "Record commission for later tracking/payout where applicable."],
   ["Unsupported transition, missing contact or invalid conversion is refused.",
    "CRM cannot bypass sale stock, price, permission or accounting checks."],
   "Lead, opportunity, quotation and commission history remain linked and reportable.",
   "A quote is intent, not stock movement or completed revenue until sale creation.",
   "CrmController/CrmService; CrmLead, CrmOpportunity, CrmQuotation/Item, CrmCommission; SRS 3.16")

uc("UC-17", "Plan and complete production",
   "Manufacturing operator; Manager as authorized supervisor",
   "The business converts components into finished goods with ledger traceability.",
   "BOM components/finished product and warehouse exist; quantities validate; actor has inventory permissions.",
   ["Create bill of materials with component quantities.",
    "Create production order for target finished quantity.",
    "Start the order.",
    "Complete order; service locks and checks component balances.",
    "Write component consumption and finished-product receipt through stock ledger.",
    "Cancel only where the state permits."],
   ["Insufficient components blocks completion with no partial completion.",
    "Invalid BOM/order state is refused."],
   "Completed order links component consumption and finished-goods receipt.",
   "Current MANUFACTURING role has inventory permissions but no sales/profit reporting.",
   "ManufacturingController/Service; ManufacturingBom/Item, ProductionOrder/Material, StockMovement; SRS 3.16")

uc("UC-18", "Use reports and read-only business intelligence",
   "Manager, Supervisor, Accountant, Cashier, Inventory Staff, HR or Manufacturing as authorized",
   "Staff need useful answers without seeing data outside their authority.",
   "Actor has the report/assistant permission; tenant and branch context are established.",
   ["Open a permitted dashboard or report.",
    "Backend scopes results by tenant, branch and role restrictions.",
    "Export if the actor has export authority.",
    "For assistant question, resolve the requested capability and check underlying data permission.",
    "Return forecast, anomaly, reorder or stockout advice only when data suffices."],
   ["Unauthorized financial or another cashier's sale request returns no protected data.",
    "Insufficient history is explained rather than fabricated.",
    "AI has no authority to alter stock, price, payment or accounting."],
   "User sees only allowed figures; read-only advice does not change business records.",
   "DASHBOARD_VIEW does not imply financial-report access; backend, not UI, is the security boundary.",
   "DashboardController, ReportController, AiController, ChatbotController, AI services; SRS 3.14-3.15")

uc("UC-19", "Ask customer support through the chatbot",
   "Customer; chatbot service",
   "A customer needs a scoped answer without staff login.",
   "Customer session is created; request uses its valid session token.",
   ["Customer creates a support session.",
    "Submit question with session token.",
    "Chatbot validates session and uses only customer-facing allowed tools.",
    "Persist conversation under session scope.",
    "Read conversation with same scope; retention job purges according to policy."],
   ["Invalid or mismatched token cannot access another customer's session.",
    "Rate limit and prompt/tool validation apply."],
   "Conversation remains customer- and tenant-scoped; no staff or cross-tenant record is disclosed.",
   "Customer session is not a staff JWT or role.",
   "ChatbotController customer routes; ChatCustomerSession, ChatConversation, ChatMessage; SRS 3.15, 6.3")

uc("UC-20", "Review audit history and organization controls",
   "Super Admin; Manager for audit reads if authorized",
   "Administrators need accountability and safe branch/warehouse setup.",
   "Actor has AUDIT_LOG_VIEW or SYSTEM_SETTINGS_MANAGE for requested operation.",
   ["Filter and page audit records by permitted fields.",
    "Inspect actor, action, entity, timestamp and before/after details where stored.",
    "Super Admin creates branch or selects branch selling warehouse.",
    "Service validates tenant, branch, active/selling-enabled/not-deleted warehouse.",
    "Update maker-checker strictness if authorized; audit the change."],
   ["Unauthorized read/write is denied.",
    "Foreign-branch/tenant, deleted, inactive or non-selling warehouse cannot become POS default."],
   "Audit/configuration state is traceable and branch selling context is valid.",
   "Manager baseline lacks SYSTEM_SETTINGS_MANAGE; these organization controls are Super Admin-only by current matrix.",
   "AuditLogController/Service, OrganizationController/Service, Branch/Warehouse, AuditLog; SRS 3.2, 3.17")

h("5. Sequence diagram sketches")
p("Notation: numbered messages run in time order. Boundary is the browser/page/API edge; "
  "Controller is the HTTP adapter; Control is the application service/use-case coordinator; "
  "Entity is persistent domain state; Database is PostgreSQL reached through repository/JDBC "
  "access. This is a deliberately simplified UML sequence sketch.")

sequence("A. Provision tenant, create Manager, prepare catalogue",
         "Platform Super Admin [actor]; Admin Console [boundary]; Organization/User/Category/Product controllers; OrganizationService/UserService/CategoryService/ProductService [control]; Organization, Branch, Warehouse, User, Role, Category, Product [entities]; PostgreSQL [database]",
         ["Super Admin -> Admin Console <<boundary>>: enter business and initial admin details",
          "Admin Console -> OrganizationController <<controller>>: POST /api/v1/organizations",
          "OrganizationController -> OrganizationService <<control>>: provision(request)",
          "OrganizationService -> Organization/Branch/Warehouse/Category/User <<entity>>: create tenant, Main Branch, warehouse, General, initial SUPER_ADMIN",
          "OrganizationService -> PostgreSQL <<database>>: commit provisioning in one transaction",
          "Tenant Super Admin -> AuthController <<controller>>: POST /auth/login",
          "AuthController -> UserService/JWT <<control>>: authenticate, load role, update last login",
          "Super Admin -> UserController <<controller>>: create Manager (actor=SUPER_ADMIN)",
          "UserService -> RoleGrantPolicy <<control>>: allow SUPER_ADMIN -> MANAGER; hash password; audit",
          "UserService -> User/Role <<entity>> -> PostgreSQL <<database>>: save Manager",
          "Manager -> CategoryController <<controller>>: POST category (CATEGORY_MANAGE)",
          "CategoryService -> Category <<entity>> -> PostgreSQL <<database>>: save hierarchy",
          "Manager -> ProductController <<controller>>: POST product (PRODUCT_CREATE)",
          "ProductService -> Product/StockMovement <<entity>> -> PostgreSQL <<database>>: save product and optional opening movement",
          "Manager -> Browser <<boundary>>: log out; client clears token/user/cache"],
         "Public /auth/register is not this path; it creates CASHIER only.")

sequence("B. Public Cashier registration and later login",
         "Prospective Cashier [actor]; Signup/Login page [boundary]; AuthController [controller]; UserService/AuthenticationManager/JwtUtil [control]; User/Role/Permission [entities]; UserRepository/PostgreSQL [database]",
         ["Prospective user -> Signup page <<boundary>>: enter identity and password",
          "Signup page -> AuthController <<controller>>: POST /auth/register",
          "AuthController -> UserRepository <<database>>: check identity uniqueness",
          "AuthController -> UserService <<control>>: registerSelfServiceUser",
          "UserService -> Role <<entity>>: force CASHIER; ignore supplied role",
          "UserService -> User <<entity>> -> PostgreSQL <<database>>: hash password; save reset-required user",
          "AuthController -> AuthenticationManager/JwtUtil <<control>>: authenticate and issue signed JWT",
          "AuthController -> Signup page <<boundary>>: return token, profile and permissions",
          "Cashier -> AuthController <<controller>>: later POST /auth/login",
          "AuthController -> UserService/UserRepository <<control/database>>: verify status, update lastLoginAt, audit",
          "AuthController -> Login page <<boundary>>: return new token/profile"])

sequence("C. Cashier completes an immediate POS sale",
         "Cashier/Customer [actors]; POS page [boundary]; SaleOrderController [controller]; POSContextService/SaleOrderService [control]; SaleOrder, SaleOrderItem, WarehouseStock, StockMovement, Payment [entities]; repositories/PostgreSQL [database]",
         ["Cashier -> POS page <<boundary>>: open till; search/scan product",
          "POS page -> SaleOrderController <<controller>>: GET /sales/pos-context",
          "Controller -> POSContextService <<control>>: resolve branch and default warehouse",
          "Service -> Branch/Warehouse/User <<entity>> -> PostgreSQL <<database>>: validate selling context",
          "Cashier -> POS page <<boundary>>: submit cart, payment method and idempotency key",
          "POS page -> SaleOrderController <<controller>>: POST /sales (SALE_CREATE)",
          "Controller -> SaleOrderService <<control>>: createSale(request, actor)",
          "SaleOrderService -> Product/WarehouseStock <<entity>>: calculate totals; enforce discounts; lock stock",
          "Service -> SaleOrder/SaleOrderItem/Movement/Payment <<entity>>: persist and deduct",
          "Service -> repositories/PostgreSQL <<database>>: commit sale, stock, payment and accounting",
          "Controller -> POS page <<boundary>>: return receipt from saved sale",
          "Cashier -> POS page <<boundary>>: print receipt or log out"])

sequence("D. Chapa checkout waits for verified payment",
         "Cashier/Customer/Chapa [actors]; POS/return page [boundary]; SaleOrder/Chapa controllers; SaleOrderService/ChapaPaymentService [control]; SaleOrder, ChapaTransaction, StockReservation, Payment, StockMovement [entities]; PostgreSQL and Chapa API",
         ["Cashier -> POS page <<boundary>>: submit cart with CHAPA",
          "POS page -> SaleOrderController <<controller>>: POST /sales",
          "SaleOrderService <<control>> -> SaleOrder/StockReservation <<entity>>: create pending sale and reserve stock",
          "ChapaPaymentController -> ChapaPaymentService <<control>>: initialize checkout",
          "ChapaPaymentService -> PostgreSQL <<database>>: persist pending tx_ref and transaction",
          "Service -> Chapa API <<external>>: initialize hosted checkout without holding DB lock",
          "Customer -> Chapa <<external>>: complete hosted payment",
          "Webhook/return -> Controller <<controller>>: send event or request verification",
          "Controller -> ChapaPaymentService <<control>> -> Chapa API: verify status/reference/amount/currency",
          "Service -> SaleOrder/Reservation/WarehouseStock/Payment <<entity>>: settle once and consume reservation",
          "Service -> PostgreSQL <<database>>: commit movement, payment, accounting and audit",
          "Failure/expiry -> Service <<control>>: release reservation; do not recognize successful payment"])

sequence("E. Inventory adjustment waits for a checker",
         "Inventory Staff [requester]; Supervisor/Manager [checker]; Inventory page [boundary]; StockMovementController [controller]; StockMovementService/StockLedgerService [control]; StockMovement/WarehouseStock/User [entity]; PostgreSQL [database]",
         ["Inventory Staff -> Inventory page <<boundary>>: enter counted quantity and reason",
          "Page -> StockMovementController <<controller>>: POST ADJUSTMENT/STOCK_COUNT",
          "Controller -> StockMovementService <<control>>: validate actor, product, location, quantity",
          "Service -> StockMovement <<entity>> -> PostgreSQL <<database>>: save PENDING; balance unchanged",
          "Supervisor -> Inventory page <<boundary>>: open pending approvals",
          "Page -> StockMovementController <<controller>>: GET /pending",
          "Supervisor -> StockMovementController <<controller>>: POST /{id}/approve or /reject",
          "Service -> StockLedgerService <<control>>: recheck pending state and self-approval",
          "Ledger service -> WarehouseStock/Movement <<entity>>: lock and apply once only when approved",
          "Service -> PostgreSQL <<database>>: persist decision, reviewer, timestamp and audit"])

sequence("F. Purchase order approval and partial receiving",
         "Manager/Buyer, Checker, Inventory Staff [actors]; Purchasing page [boundary]; PurchaseOrderController [controller]; PurchaseOrderService/StockLedgerService [control]; PurchaseOrder/Items/Supplier/WarehouseStock/Movement [entities]; PostgreSQL [database]",
         ["Manager -> Purchasing page <<boundary>>: draft order with supplier, lines, warehouse",
          "Page -> PurchaseOrderController <<controller>>: POST /purchases",
          "Controller -> PurchaseOrderService <<control>>: create and evaluate policy",
          "Service -> PurchaseOrder/Items <<entity>> -> PostgreSQL <<database>>: save draft; stock unchanged",
          "Independent checker -> Controller: POST /purchases/{id}/approve",
          "PurchaseOrderService <<control>>: enforce maker-checker; record approver/time",
          "Inventory Staff -> Controller: POST /{id}/receive-partial with quantities and idempotency key",
          "Service -> PurchaseOrder <<entity>>: lock and validate state/line bounds",
          "Service -> StockLedgerService <<control>> -> WarehouseStock/Movement <<entity>>: post received units",
          "Service -> PostgreSQL <<database>>: save counts, receiver, status and accounting"])

sequence("G. Supervisor approves Cashier void/refund request",
         "Cashier [requester]; Supervisor/Manager [checker]; Sales page [boundary]; SaleOrderController [controller]; SaleOrderService [control]; SaleOrder/Payment/Movement/WarehouseStock [entities]; PostgreSQL [database]",
         ["Cashier -> Sales page <<boundary>>: choose sale and enter reason",
          "Page -> SaleOrderController <<controller>>: POST void-request or refund-request",
          "Service <<control>> -> SaleOrder <<entity>> -> PostgreSQL <<database>>: save PENDING request and requester",
          "Supervisor -> Sales approvals page <<boundary>>: open queue",
          "Page -> Controller: GET /sales/approvals",
          "Supervisor -> Controller: POST void-approve or refund-approve",
          "SaleOrderService <<control>>: check separate permission and revalidate under lock",
          "Service -> SaleOrder/Payment/Movement/WarehouseStock <<entity>>: reverse effects once",
          "Service -> PostgreSQL <<database>>: save decision, reviewer, reversals and audit",
          "Alternative reject -> service: mark REJECTED; original sale effects remain"])

sequence("H. Accountant reviews journals and closes a period",
         "Accountant [actor]; Finance page [boundary]; AccountingController [controller]; AccountingService [control]; JournalEntry/Line/Period/Payment [entities]; PostgreSQL [database]",
         ["Operational service -> AccountingService <<control>>: idempotent synchronization event",
          "AccountingService -> JournalEntry/JournalLine <<entity>>: construct balanced debit/credit entry",
          "Service -> PostgreSQL <<database>>: persist journal/sync state once",
          "Accountant -> Finance page <<boundary>>: request ledger, trial balance, P&L, AR/AP",
          "Page -> AccountingController <<controller>>: GET report route",
          "Controller -> AccountingService <<control>>: authorize, scope and aggregate",
          "Accountant -> Controller: POST journal post or period close",
          "Service -> AccountingPeriod/JournalEntry <<entity>>: validate balance and OPEN status",
          "Service -> PostgreSQL <<database>>: commit posted/closed status and audit",
          "Correction -> AccountingService: create reversal; do not edit posted journal"])

sequence("I. HR prepares payroll and finalizes a period",
         "HR/Accountant/Manager [actors]; HR/Payroll pages [boundary]; Hr/Payroll controllers; HrService/PayrollService [control]; User/Leave/PayrollProfile/Period/Item/TaxRule [entities]; PostgreSQL [database]",
         ["HR -> HR page <<boundary>>: record attendance, leave or employment contract",
          "Page -> HrController <<controller>>: POST /hr/attendance, /leave or /contracts",
          "Controller -> HrService <<control>> -> HR entities <<entity>> -> PostgreSQL: validate and persist",
          "Authorized reviewer -> HrController: approve/reject leave",
          "HR -> Payroll page <<boundary>>: review profile and open payroll period",
          "Page -> PayrollController <<controller>>: POST profile/period operations",
          "PayrollService -> Profile/TaxRule/Period/Item <<entity>>: calculate using verified rules",
          "Service -> PostgreSQL <<database>>: save period and items idempotently",
          "Authorized finalizer -> PayrollController: POST finalize, then pay",
          "PayrollService -> AccountingService <<control>>: synchronize payroll once",
          "PayrollService -> PostgreSQL <<database>>: persist final state and payslip source data"])

sequence("J. Manufacturing consumes components and receives finished goods",
         "Manufacturing operator [actor]; Production page [boundary]; ManufacturingController [controller]; ManufacturingService/StockLedgerService [control]; BOM/ProductionOrder/Materials/WarehouseStock/Movement [entities]; PostgreSQL [database]",
         ["Operator -> Production page <<boundary>>: define BOM and production quantity",
          "Page -> ManufacturingController <<controller>>: POST /manufacturing/boms",
          "Controller -> ManufacturingService <<control>> -> BOM/Items <<entity>> -> PostgreSQL: save recipe",
          "Operator -> Controller: POST /manufacturing/orders then /{id}/start",
          "Service -> ProductionOrder/Materials <<entity>> -> PostgreSQL: create and transition",
          "Operator -> Controller: POST /{id}/complete",
          "ManufacturingService -> StockLedgerService <<control>>: lock and validate component balances",
          "Ledger service -> WarehouseStock/Movement <<entity>>: consume components and receive finished item",
          "Service -> PostgreSQL <<database>>: commit movements and completion atomically",
          "Insufficient component stock -> error; no partial completion"])

sequence("K. Customer asks the support chatbot",
         "Customer [actor]; Customer chat UI [boundary]; ChatbotController [controller]; ChatbotService/ToolRegistry [control]; ChatCustomerSession/Conversation/Message [entities]; PostgreSQL [database]",
         ["Customer -> Chat UI <<boundary>>: create support session",
          "UI -> ChatbotController <<controller>>: POST /chatbot/customer/session",
          "Controller -> ChatbotService <<control>>: create scoped session",
          "Service -> ChatCustomerSession <<entity>> -> PostgreSQL <<database>>: store session binding",
          "Customer -> UI <<boundary>>: submit question with session token",
          "UI -> ChatbotController: POST /chatbot/customer/ask",
          "Controller -> ChatbotService/ToolRegistry <<control>>: validate session and allowed tools",
          "Service -> Conversation/Message <<entity>> -> PostgreSQL: persist scoped exchange",
          "Controller -> UI <<boundary>>: return answer for this session",
          "Different session token -> service: deny access"])

h("6. OOP class diagram sketch")
p("Conceptual UML relationships for the main domain. Services/repositories are collaborators, "
  "not entities. Multiplicities are shown next to the relationships.")
code("""                       +----------------------+
                       | Organization         |
                       | tenantId, name, slug |
                       +----------+-----------+
                                  1
                                  | 1..*
                       +----------v-----------+
                       | Branch               |----0..1 default warehouse----+
                       | active, selling      |                               |
                       +---+--------------+---+                               |
                           |              |                                   |
                         1..*             0..*                                 |
                   +-------v---+      +---v----------------+                   |
                   | Warehouse |      | User               |                   |
                   +-----+-----+      | status, tenantId   |                   |
                         |             +---+-----------+----+                   |
                         |                 |           |                        |
                         |               * |           | *                      |
                         |            +----v---+   +---v----------+              |
                         |            | Role   |---| Permission   |              |
                         |            +--------+ * | name         |              |
                         |             role_permissions              |
     +-------------------+----------------------+                    |
     |                                          |                    |
+----v--------+ 1       * +-------------------+ *       1 +----------v-----+
| Product     |----------| WarehouseStock    |-----------| Warehouse     |
| sku, prices |           | quantity, cost     |            +---------------+
+----+-----+--+           +-------------------+
     |     |
   0..1    | 1
+----v--+  +----------------------+
|Category|  | StockMovement       |---- created/approved by ----> User
+-------+  | type, qty, status   |---- source/destination -------> Warehouse
           +----------------------+

+----------------+ 1      1..* +------------------+ *       1 +---------+
| SaleOrder      |-------------| SaleOrderItem    |-----------| Product |
| totals/status  |             | qty/price/cost   |           +---------+
+---+------------+             +------------------+
    |----0..* Payment     |----0..1 Customer
    |----0..* ReturnOrderItem (return references original line)

+----------------+ 1      1..* +---------------------+ *       1 +---------+
| PurchaseOrder  |-------------| PurchaseOrderItem  |-----------| Product |
| supplier/state |             | qty/received/cost   |           +---------+
+---+------------+             +---------------------+
    |----1 Supplier      |----1 Warehouse     |----0..* Payment

+----------------+ 1      1..* +----------------+ 1      1..* +---------+
| JournalEntry   |-------------| JournalLine    |-------------| Account |
| period/status  |             | debit, credit  |             | parent  |
+----------------+             +----------------+             +---------+

Services: SaleOrderService, PurchaseOrderService, StockLedgerService,
AccountingService, ApprovalService. Repositories persist entities to PostgreSQL.""")
p("OOP reading: SaleOrderController is an HTTP adapter. SaleOrderService coordinates "
  "SaleOrder/SaleOrderItem, warehouse balances, movements, payments and accounting inside "
  "a transaction. DTOs are API contracts; entities are persisted domain state; repositories "
  "separate persistence from business decisions.")

h("7. Entity-relationship diagram sketch")
p("Table-oriented core ERD. TenantScopedEntity contributes tenant_id and common audit/version "
  "fields to many tenant-owned records. The Flyway schema has further keys/check constraints "
  "omitted here for readability.")
code("""ORGANIZATIONS (tenant_id PK)
  1 |----< BRANCHES (id PK, tenant_id, organization_tenant_id FK)
       |----< WAREHOUSES (id PK, branch_id FK, tenant_id)
       |       ^ default_selling_warehouse_id FK (optional)
       |----< USERS (id PK, tenant_id, role_id FK, branch_id FK)
                    |----< user_granted_permissions >---- PERMISSIONS
                    |----< user_revoked_permissions >--- PERMISSIONS
                    +---- role_id FK -> ROLES
ROLES (id PK) 1 ----< role_permissions >---- 1 PERMISSIONS (id PK)

CATEGORIES (id PK, tenant_id, parent_id self-FK)
  1 |----< PRODUCTS (id PK, tenant_id, category_id FK)
              | 1
              +----< WAREHOUSE_STOCK (product_id FK, warehouse_id FK,
                       UNIQUE(product_id, warehouse_id), quantity, average_cost)
              +----< STOCK_MOVEMENTS (product_id FK, warehouse_id FK,
                       destination_warehouse_id FK, created_by/approved_by -> USERS)

CUSTOMERS 1 ----< SALE_ORDERS (customer_id FK, branch_id/warehouse_id/created_by FKs)
SALE_ORDERS 1 ----< SALE_ORDER_ITEMS (sale_order_id FK, product_id FK)
SALE_ORDERS 1 ----< PAYMENTS (sale_order_id FK, amount, direction, status)
SALE_ORDER_ITEMS ----< RETURN_ORDER_ITEMS (source sale line, product, quantity)

SUPPLIERS 1 ----< PURCHASE_ORDERS (supplier_id/warehouse_id/created_by FKs)
PURCHASE_ORDERS 1 ----< PURCHASE_ORDER_ITEMS (purchase_order_id FK, product_id FK)
PURCHASE_ORDERS 1 ----< PAYMENTS (purchase_order_id FK)
SALE_ORDERS / PURCHASE_ORDERS ----< RETURN_ORDERS ----< RETURN_ORDER_ITEMS

ACCOUNTS (id PK, parent_account_id self-FK)
  1 |----< JOURNAL_LINES (account_id FK, journal_entry_id FK)
JOURNAL_ENTRIES (id PK, accounting_period_id FK, status) 1 ----< JOURNAL_LINES
ACCOUNTING_PERIODS (code/id, status, close/reopen actor references)
BANK_ACCOUNTS 1 ----< BANK_TRANSACTIONS; BANK_ACCOUNTS 1 ----< RECONCILIATIONS
APPROVAL_REQUESTS 1 ----< APPROVAL_HISTORY (actor_id -> USERS)
AUDIT_LOGS (actor, action, entity, timestamp, tenant scope where applicable)""")
h("Relationships that matter in practice", 2)
for x in [
    "User -> Role is many-to-one; Role <-> Permission is many-to-many through role_permissions.",
    "Product <-> Warehouse is represented by WarehouseStock, which stores the balance/cost and unique product-warehouse pair.",
    "A transfer has linked outgoing/incoming movement rows; it is not one balance-only update.",
    "SaleOrder/PurchaseOrder own multiple line items; Payment links to the source document.",
    "A branch default warehouse must be same-branch, same-tenant, active, sellable and not deleted.",
    "ApprovalRequest/History captures generic decisions; some workflows also store explicit domain requester/approver fields.",
    "Tenant identity is a security boundary from the authenticated principal, not a client-provided filter."
]:
    bullet(x)

h("8. Workflow state and control summary")
table(["Workflow", "Before decision", "Decision", "Effect"], [
    ("Stock adjustment/count", "PENDING; balance unchanged", "Approve once or reject with reason",
     "Approval applies movement; rejection changes no quantity."),
    ("Sale void/refund", "PENDING request", "Separate authorized reviewer decides",
     "Only approval reverses stock/payment/accounting."),
    ("Purchase order", "Draft/pending; no stock", "Checker approves; receiver posts goods",
     "Only actual full/partial receipt adds stock."),
    ("Return", "PENDING; no stock/balance change", "Authorized return approver decides",
     "Approval posts reversal; rejection does nothing."),
    ("Chapa", "Pending transaction; reservation active", "Provider-side verified result",
     "Success consumes/deducts once; failure/cancel/expiry releases."),
    ("Journal", "Draft/unposted", "Balanced entry in open period is posted",
     "Posted entry is immutable; correction is reversal."),
    ("Expense", "PENDING", "Manager/Accountant approves or rejects",
     "Only approved expense appears in financial summaries.")
], [1600, 2350, 2500, 2910])
h("Common states", 2)
for x in [
    "User: ACTIVE / INACTIVE / SUSPENDED plus soft-delete flag.",
    "StockMovement: PENDING / APPROVED / REJECTED; type explains the reason for movement.",
    "PurchaseOrder: DRAFT/PENDING_APPROVAL -> ORDERED -> PARTIALLY_RECEIVED -> RECEIVED, with rejected/cancelled/returned paths.",
    "Return: PENDING -> APPROVED or REJECTED.",
    "Chapa: PENDING -> COMPLETED / FAILED / CANCELLED / EXPIRED / UNKNOWN; late payment has reconciliation handling.",
    "AccountingPeriod: OPEN or CLOSED; closed periods refuse postings."
]:
    bullet(x)

h("9. Role-to-use-case map")
table(["Role", "Relevant sequence sketches", "Use cases"], [
    ("Super Admin", "A, B, H, I", "UC-01, UC-03, UC-20; tenant provisioning and broad administration."),
    ("Manager", "A, C, E, F, G, I", "UC-03-06, UC-08-13, UC-16-20."),
    ("Supervisor", "E, G, reports", "UC-05, UC-08, UC-18; approvals/oversight, not staff/catalogue writes."),
    ("Cashier", "B, C, D, G", "UC-02, UC-06-08, UC-18; POS, own sales, request reversals."),
    ("Inventory Staff", "E, F", "UC-04-05, receiving in UC-09."),
    ("Accountant", "H, D", "UC-09-13, UC-15, UC-18; finance and close."),
    ("HR", "I", "UC-03, UC-14-15; workforce/payroll, with role grant caveat."),
    ("Manufacturing", "J", "UC-04-05, UC-17-18; BOM/production/stock."),
    ("Storekeeper alias", "E, F", "Inventory Staff-equivalent legacy account."),
    ("Customer", "K", "UC-19 only; scoped customer chatbot.")
], [1750, 1800, 5810])

h("10. Implementation facts and caveats")
p("This is a repository analysis, not a fresh production smoke test. These details are "
  "important when the document is used for training, design review or acceptance.")
for x in [
    "Organization provisioning creates Main Branch, main selling warehouse/default link, General category and first tenant SUPER_ADMIN.",
    "Public registration fixes CASHIER. Initial SUPER_ADMIN is created through organization provisioning.",
    "Current role map allows SUPER_ADMIN to assign ACCOUNTANT, HR and MANUFACTURING; Manager can assign HR and MANUFACTURING but not Accountant.",
    "Manager baseline lacks SYSTEM_SETTINGS_MANAGE, although organization endpoints require it for branch creation and default selling warehouse configuration.",
    "HR has STAFF_CREATE in the current matrix, but RoleGrantPolicy only allows SUPER_ADMIN/MANAGER to grant roles. HR onboarding that must create a role-bearing user may be denied.",
    "Supervisor baseline lacks generic RETURN_APPROVE. Sale void/refund approval and stock-adjustment approval are separate workflows.",
    "Logout is browser-side state clearing; server-side token revocation/refresh rotation are listed as not implemented in the SRS.",
    "AI is read-only. The resolved question is checked against the required report permission; AI cannot approve or mutate business records."
]:
    bullet(x)
h("Documentation mismatches and limits", 2)
for x in [
    "docs/roles-and-permissions.md and comments in RolePermissionCatalog include older assignability statements. The current ASSIGNABLE_ROLES map is what RoleGrantPolicy reads.",
    "The working tree has uncommitted RolePermissionCatalog/test changes. HR, MANUFACTURING and the updated role matrix are described as current checkout state; verify the deployed revision before calling them production behavior.",
    "Some endpoints use broad inventory/staff authorities. This guide does not invent a narrower rule than the controller/service code enforces.",
    "SRS test counts and capability statuses are cited as project evidence, not independently re-run here."
]:
    bullet(x)
h("Recommended maintainer checks", 2)
for x in [
    "Align RolePermissionCatalog comments, docs/roles-and-permissions.md, SRS and role tests with the final assignment matrix.",
    "Decide whether HR should provision staff roles; if yes, define a bounded allowed-role set and test both onboarding and escalation denials.",
    "Decide whether Manager should configure branches/default warehouses; otherwise make Super Admin-only behavior explicit.",
    "Decide whether server-side logout/revocation is required; if yes, implement and test invalidation.",
    "Keep generic return approval tests separate from sale void/refund and stock-adjustment approval tests."
]:
    bullet(x)

h("Appendix A. Evidence map")
table(["Topic", "Principal repository sources"], [
    ("Roles/security", "backend/src/main/java/com/inventory/backend/security/RolePermissionCatalog.java; RoleGrantPolicy.java; SecurityConfig.java; docs/roles-and-permissions.md"),
    ("Registration/staff", "controller/AuthController.java; UserController.java; StaffController.java; service/UserService.java; model/User.java"),
    ("Organization", "controller/OrganizationController.java; service/OrganizationService.java; model/Organization.java, Branch.java, Warehouse.java"),
    ("Catalogue/inventory", "controller/CategoryController.java, ProductController.java, StockMovementController.java; CategoryService/ProductService/StockLedgerService; Category/Product/WarehouseStock/StockMovement"),
    ("Sales/payments", "controller/SaleOrderController.java, PaymentController.java, chapa/ChapaPaymentController.java, ChapaWebhookController.java; SaleOrderService; SaleOrder/SaleOrderItem/Payment"),
    ("Procurement/returns", "controller/PurchaseOrderController.java, ReturnController.java; PurchaseOrderService/ReturnService; PurchaseOrder/PurchaseOrderItem/ReturnOrder"),
    ("Finance/tax", "AccountingController.java, FinanceController.java, TaxController.java, BankController.java; AccountingService/FinanceService/TaxService"),
    ("HR/CRM/manufacturing", "HrController.java, PayrollController.java, CrmController.java, ManufacturingController.java; corresponding service/model packages"),
    ("Architecture/requirements", "docs/requirements/SRS.md; docs/architecture/domain-models.md; docs/architecture/database-design.md; docs/architecture/stockflow-architecture.md; docs/API_ENDPOINT_AUDIT.md")
], [2050, 7310])
h("Appendix B. Related project references")
for x in [
    "README.md",
    "docs/requirements/SRS.md",
    "docs/architecture/domain-models.md",
    "docs/architecture/database-design.md",
    "docs/architecture/stockflow-architecture.md",
    "docs/roles-and-permissions.md",
    "docs/payments-chapa.md",
    "docs/quality/requirements-traceability-matrix.md",
    "backend/src/main/resources/db/migration/"
]:
    bullet(x)
p("End of document.", bold=True, color="183B5B", before=220, align="center")

body = "".join(blocks)
styles = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Aptos" w:hAnsi="Aptos"/><w:sz w:val="20"/><w:lang w:val="en-US"/></w:rPr></w:rPrDefault></w:docDefaults>
<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:rPr><w:rFonts w:ascii="Aptos" w:hAnsi="Aptos"/><w:sz w:val="20"/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="Title"><w:name w:val="Title"/><w:basedOn w:val="Normal"/><w:pPr><w:jc w:val="center"/></w:pPr><w:rPr><w:b/><w:color w:val="183B5B"/><w:sz w:val="60"/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="Subtitle"><w:name w:val="Subtitle"/><w:basedOn w:val="Normal"/><w:pPr><w:jc w:val="center"/></w:pPr><w:rPr><w:color w:val="2E75A3"/><w:sz w:val="42"/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/><w:qFormat/><w:pPr><w:keepNext/><w:spacing w:before="300" w:after="120"/></w:pPr><w:rPr><w:b/><w:color w:val="183B5B"/><w:sz w:val="32"/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="heading 2"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/><w:qFormat/><w:pPr><w:keepNext/><w:spacing w:before="220" w:after="100"/></w:pPr><w:rPr><w:b/><w:color w:val="2E75A3"/><w:sz w:val="25"/></w:rPr></w:style>
</w:styles>"""
doc = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
       '<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" '
       'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">'
       f'<w:body>{body}<w:sectPr><w:pgSz w:w="12240" w:h="15840"/>'
       '<w:pgMar w:top="1100" w:right="1440" w:bottom="1100" w:left="1440" '
       'w:header="500" w:footer="500" w:gutter="0"/></w:sectPr></w:body></w:document>')
ct = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
      '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
      '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
      '<Default Extension="xml" ContentType="application/xml"/>'
      '<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>'
      '<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>'
      '</Types>')
root_rels = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
             '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
             '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>'
             '</Relationships>')
doc_rels = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
            '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
            '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>'
            '</Relationships>')

OUTPUT.parent.mkdir(parents=True, exist_ok=True)
with ZipFile(OUTPUT, "w", ZIP_DEFLATED) as z:
    z.writestr("[Content_Types].xml", ct)
    z.writestr("_rels/.rels", root_rels)
    z.writestr("word/document.xml", doc)
    z.writestr("word/styles.xml", styles)
    z.writestr("word/_rels/document.xml.rels", doc_rels)
print(f"Created {OUTPUT} ({OUTPUT.stat().st_size:,} bytes)")
