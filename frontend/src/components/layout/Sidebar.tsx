'use client';
import React, { useState } from 'react';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import {
  LayoutDashboard, Package, Warehouse, ShoppingCart, TruckIcon,
  Users, Building2, DollarSign, BarChart3, Shield, Settings,
  ChevronDown, ChevronRight, Menu, X, Activity, Sparkles,
  BookOpen, Factory,
} from 'lucide-react';
import { cn } from '@/lib/utils';
import { useAuth } from '@/lib/auth/AuthProvider';
import { getDisplayLabel, useLocale } from '@/i18n';

const NAV_TRANSLATIONS: Record<string, string> = {
  Dashboard: 'navigation.dashboard',
  Inventory: 'navigation.inventory',
  Products: 'navigation.products',
  Categories: 'navigation.categories',
  'Stock Overview': 'navigation.stockOverview',
  'Stock Movements': 'navigation.stockMovements',
  Adjustments: 'navigation.adjustments',
  Approvals: 'navigation.approvals',
  Warehouses: 'navigation.warehouses',
  Transfers: 'navigation.transfers',
  Sales: 'navigation.sales',
  'New Sale / POS': 'navigation.newSalePos',
  'Sales Orders': 'navigation.salesOrders',
  Customers: 'navigation.customers',
  Purchases: 'navigation.purchases',
  'New Purchase': 'navigation.newPurchase',
  'Purchase Orders': 'navigation.purchaseOrders',
  Returns: 'navigation.returns',
  Suppliers: 'navigation.suppliers',
  'Human Resources': 'navigation.humanResources',
  'CRM & Advanced Sales': 'navigation.crm',
  Manufacturing: 'navigation.manufacturing',
  Finance: 'navigation.finance',
  'Finance Overview': 'navigation.financeOverview',
  Payments: 'navigation.payments',
  Expenses: 'navigation.expenses',
  Receivables: 'navigation.receivables',
  Payables: 'navigation.payables',
  'Profit & Loss': 'navigation.profitLoss',
  Accounting: 'navigation.accounting',
  'Accountant Dashboard': 'navigation.accountantDashboard',
  'Chart of Accounts': 'navigation.chartOfAccounts',
  'Journal Entries': 'navigation.journalEntries',
  'General Ledger': 'navigation.generalLedger',
  'Trial Balance': 'navigation.trialBalance',
  'Balance Sheet': 'navigation.balanceSheet',
  'Cash Flow': 'navigation.cashFlow',
  'Fiscal Periods': 'navigation.fiscalPeriods',
  'Bank & Cash': 'navigation.bankCash',
  Reconciliation: 'navigation.reconciliation',
  Reports: 'navigation.reports',
  'Sales Report': 'navigation.salesReport',
  'Purchase Report': 'navigation.purchaseReport',
  'Income & Cash Flow': 'navigation.cashFlow',
  'Inventory Report': 'navigation.inventoryReport',
  'Inventory Value': 'navigation.inventoryValue',
  'Tax Report': 'navigation.taxReport',
  'Payroll Report': 'navigation.payrollReport',
  Compliance: 'navigation.compliance',
  'Tax Management': 'navigation.taxManagement',
  'Tax Rules': 'navigation.taxRules',
  'Payroll Management': 'navigation.payrollManagement',
  'Payroll Profiles': 'navigation.payrollProfiles',
  Intelligence: 'navigation.intelligence',
  Assistant: 'navigation.assistant',
  'Forecast & Alerts': 'navigation.forecastAlerts',
  'Model Evaluation': 'navigation.modelEvaluation',
  'Assistant Queries': 'navigation.assistantQueries',
  'Staff Management': 'navigation.staffManagement',
  'Approvals Center': 'navigation.approvalsCenter',
  'Audit Logs': 'navigation.auditLogs',
  Settings: 'navigation.settings',
};

/**
 * Navigation is gated on *permissions*, not role names.
 *
 * The previous shape was `roles?: string[]`, which had two problems: it
 * duplicated the backend's authority rules in the UI (so they could disagree),
 * and it could not express a rule like "may see sales but not profit" — the
 * whole Reports group was one role list, so a Supervisor had to be shown the
 * entire section or none of it.
 *
 * `anyOf` means "needs at least one of these". A Super Admin satisfies
 * everything through `hasPermission`, so no item needs to name that role.
 */
interface NavChild {
  label: string;
  href: string;
  /** Permissions that grant access to this entry. Empty means visible to all. */
  anyOf?: string[];
}
interface NavItem {
  label: string;
  href?: string;
  icon: React.ReactNode;
  anyOf?: string[];
  children?: NavChild[];
}

const navItems: NavItem[] = [
  { label: 'Dashboard', href: '/dashboard', icon: <LayoutDashboard size={18} />, anyOf: ['DASHBOARD_VIEW'] },
  {
    label: 'Inventory', icon: <Warehouse size={18} />,
    children: [
      { label: 'Products', href: '/products', anyOf: ['PRODUCT_READ', 'INVENTORY_READ'] },
      { label: 'Categories', href: '/categories', anyOf: ['PRODUCT_READ', 'INVENTORY_READ', 'CATEGORY_MANAGE'] },
      { label: 'Stock Overview', href: '/inventory', anyOf: ['INVENTORY_READ'] },
      { label: 'Stock Movements', href: '/inventory/movements', anyOf: ['INVENTORY_READ', 'STOCK_MOVEMENT_READ'] },
      // Submitting an adjustment; the approval queue is a separate entry below.
      { label: 'Adjustments', href: '/inventory/adjustments', anyOf: ['INVENTORY_ADJUST', 'STOCK_ADJUSTMENT_APPROVE'] },
      { label: 'Approvals', href: '/inventory/approvals', anyOf: ['STOCK_ADJUSTMENT_APPROVE'] },
      { label: 'Warehouses', href: '/warehouses', anyOf: ['WAREHOUSE_READ', 'INVENTORY_READ'] },
      { label: 'Transfers', href: '/inventory/transfers', anyOf: ['INVENTORY_TRANSFER'] },
    ],
  },
  {
    label: 'Sales', icon: <ShoppingCart size={18} />,
    children: [
      { label: 'New Sale / POS', href: '/sales/pos', anyOf: ['SALE_CREATE'] },
      { label: 'Sales Orders', href: '/sales', anyOf: ['SALE_READ'] },
      { label: 'Approvals', href: '/sales/approvals', anyOf: ['SALE_VOID_APPROVE', 'SALE_REFUND_APPROVE'] },
      { label: 'Customers', href: '/customers', anyOf: ['CUSTOMER_READ', 'CUSTOMER_CREATE'] },
    ],
  },
  {
    label: 'Purchases', icon: <TruckIcon size={18} />,
    children: [
      { label: 'New Purchase', href: '/purchases/new', anyOf: ['PURCHASE_CREATE'] },
      { label: 'Purchase Orders', href: '/purchases', anyOf: ['PURCHASE_READ'] },
      { label: 'Returns', href: '/purchases/returns', anyOf: ['RETURN_READ'] },
      { label: 'Suppliers', href: '/suppliers', anyOf: ['SUPPLIER_READ'] },
    ],
  },
  { label: 'Human Resources', href: '/hr', icon: <Users size={18} />, anyOf: ['STAFF_VIEW', 'USER_READ', 'PAYROLL_SUMMARY_VIEW'] },
  { label: 'CRM & Advanced Sales', href: '/crm', icon: <Building2 size={18} />, anyOf: ['CUSTOMER_READ', 'SALE_READ'] },
  { label: 'Manufacturing', href: '/manufacturing', icon: <Factory size={18} />, anyOf: ['INVENTORY_READ'] },
  {
    // Split so that a Manager or Accountant sees money but not necessarily the
    // P&L; previously the whole group shared one role list.
    label: 'Finance', icon: <DollarSign size={18} />,
    children: [
      { label: 'Finance Overview', href: '/finance', anyOf: ['FINANCIAL_REPORT_VIEW', 'TAX_DASHBOARD_VIEW', 'PAYROLL_SUMMARY_VIEW'] },
      { label: 'Payments', href: '/finance/payments', anyOf: ['PAYMENT_READ', 'PAYMENT_CREATE'] },
      { label: 'Expenses', href: '/finance/expenses', anyOf: ['EXPENSE_READ', 'EXPENSE_CREATE'] },
      { label: 'Receivables', href: '/finance/receivables', anyOf: ['RECEIVABLE_READ'] },
      { label: 'Payables', href: '/finance/payables', anyOf: ['PAYABLE_READ'] },
      // Profit is the single most sensitive figure, so it stands on its own.
      { label: 'Profit & Loss', href: '/finance/profit-loss', anyOf: ['PROFIT_LOSS_READ'] },
    ],
  },
  {
    label: 'Accounting', icon: <BookOpen size={18} />,
    anyOf: ['ACCOUNTING_VIEW', 'ACCOUNTING_REPORTS_VIEW', 'TAX_DASHBOARD_VIEW'],
    children: [
      { label: 'Accountant Dashboard', href: '/accountant', anyOf: ['ACCOUNTING_VIEW', 'TAX_DASHBOARD_VIEW', 'PAYROLL_SUMMARY_VIEW'] },
      { label: 'Chart of Accounts', href: '/accountant/chart-of-accounts', anyOf: ['ACCOUNTING_VIEW'] },
      { label: 'Journal Entries', href: '/accountant/journal', anyOf: ['ACCOUNTING_VIEW', 'ACCOUNTING_JOURNAL_CREATE', 'ACCOUNTING_JOURNAL_POST'] },
      { label: 'General Ledger', href: '/accountant/ledger', anyOf: ['ACCOUNTING_VIEW'] },
      { label: 'Trial Balance', href: '/accountant/trial-balance', anyOf: ['ACCOUNTING_VIEW', 'ACCOUNTING_REPORTS_VIEW'] },
      { label: 'Accountant P&L', href: '/accountant/profit-loss', anyOf: ['ACCOUNTING_REPORTS_VIEW', 'PROFIT_LOSS_READ'] },
      { label: 'Balance Sheet', href: '/accountant/balance-sheet', anyOf: ['ACCOUNTING_REPORTS_VIEW'] },
      { label: 'Cash Flow', href: '/accountant/cash-flow', anyOf: ['ACCOUNTING_REPORTS_VIEW', 'FINANCIAL_REPORT_VIEW'] },
      { label: 'Fiscal Periods', href: '/accountant/periods', anyOf: ['ACCOUNTING_VIEW', 'ACCOUNTING_PERIOD_CLOSE'] },
      { label: 'Bank & Cash', href: '/accountant/banking', anyOf: ['ACCOUNTING_VIEW', 'BANK_ACCOUNT_MANAGE', 'ACCOUNTING_RECONCILE'] },
      { label: 'AR/AP Aging & Credit Notes', href: '/accountant/credit-notes', anyOf: ['ACCOUNTING_VIEW', 'RECEIVABLE_READ', 'PAYABLE_READ'] },
      { label: 'Reconciliation', href: '/accountant/reconciliation', anyOf: ['ACCOUNTING_RECONCILE', 'ACCOUNTING_VIEW'] },
      { label: 'Tax & Compliance', href: '/accountant/tax-compliance', anyOf: ['TAX_DASHBOARD_VIEW', 'ACCOUNTING_VIEW'] },
      { label: 'Payroll Accounting', href: '/accountant/payroll', anyOf: ['PAYROLL_SUMMARY_VIEW', 'ACCOUNTING_VIEW'] },
    ],
  },
  {
    label: 'Reports', icon: <BarChart3 size={18} />,
    children: [
      { label: 'Sales Report', href: '/reports/sales', anyOf: ['SALES_REPORT_VIEW', 'REPORT_VIEW'] },
      { label: 'Purchase Report', href: '/reports/purchases', anyOf: ['PURCHASE_READ'] },
      { label: 'Income & Cash Flow', href: '/reports/financial', anyOf: ['FINANCIAL_REPORT_VIEW'] },
      { label: 'Inventory Report', href: '/reports/inventory', anyOf: ['INVENTORY_REPORT_VIEW', 'LOW_STOCK_REPORT_VIEW', 'REPORT_VIEW'] },
      { label: 'Inventory Value', href: '/reports/inventory-value', anyOf: ['INVENTORY_VALUE_VIEW'] },
      { label: 'Tax Report', href: '/reports/tax', anyOf: ['TAX_DASHBOARD_VIEW', 'TAX_REPORT_VIEW'] },
      { label: 'Payroll Report', href: '/reports/payroll', anyOf: ['PAYROLL_SUMMARY_VIEW'] },
      // Profit & Loss, receivables and payables stay under Finance, where they
      // already were. Repeating a route in two groups means two links to one
      // page and an active-highlight that matches both.
    ],
  },
  {
    label: 'Compliance', icon: <Shield size={18} />,
    children: [
      { label: 'Compliance Overview', href: '/compliance', anyOf: ['COMPLIANCE_VIEW', 'TAX_DASHBOARD_VIEW'] },
      { label: 'Tax Management', href: '/tax', anyOf: ['TAX_DASHBOARD_VIEW'] },
      { label: 'Tax Rules', href: '/tax/rules', anyOf: ['TAX_RULE_VIEW'] },
      { label: 'Payroll Management', href: '/payroll', anyOf: ['PAYROLL_SUMMARY_VIEW'] },
      { label: 'Payroll Profiles', href: '/payroll/profiles', anyOf: ['PAYROLL_DETAIL_VIEW'] },
      { label: 'Accountant Dashboard', href: '/accountant', anyOf: ['TAX_DASHBOARD_VIEW', 'PAYROLL_SUMMARY_VIEW'] },
    ],
  },
  {
    // Read-only analysis. Nothing in this group can change stock, approve a
    // payment or post an accounting entry — there are deliberately no AI write
    // permissions to grant, so a role either sees this section or does not.
    label: 'Intelligence', icon: <Sparkles size={18} />,
    children: [
      // The chatbot. Its tools are permission-checked on the
      // server, so the entry only needs the one permission
      // that gates the endpoints.
      { label: 'Assistant', href: '/assistant', anyOf: ['AI_ASSISTANT_USE'] },
      { label: 'Forecast & Alerts', href: '/reports/ai', anyOf: ['AI_INSIGHT_VIEW', 'AI_FORECAST_VIEW'] },
      { label: 'Model Evaluation', href: '/reports/ai/models', anyOf: ['AI_MODEL_VIEW'] },
      { label: 'Assistant Queries', href: '/reports/ai/queries', anyOf: ['AI_QUERY_LOG_VIEW'] },
    ],
  },
  { label: 'Staff Management', href: '/staff', icon: <Shield size={18} />, anyOf: ['STAFF_VIEW', 'USER_READ'] },
  {
    label: 'Approvals Center',
    href: '/approvals',
    icon: <Shield size={18} />,
    anyOf: ['SALE_VOID_APPROVE', 'SALE_REFUND_APPROVE', 'STOCK_ADJUSTMENT_APPROVE', 'EXPENSE_APPROVE', 'RETURN_APPROVE', 'PURCHASE_APPROVE', 'AUDIT_LOG_VIEW'],
  },
  { label: 'Audit Logs', href: '/audit-logs', icon: <Activity size={18} />, anyOf: ['AUDIT_LOG_VIEW'] },
  { label: 'Settings', href: '/settings', icon: <Settings size={18} />, anyOf: ['SYSTEM_SETTINGS_MANAGE', 'SETTINGS_VIEW'] },
];

const DEFAULT_EXPANDED = ['Inventory', 'Sales', 'Finance', 'Accounting', 'Purchases'];

/**
 * The avatar letter for a user.
 *
 * <p>Defensive about both fields being absent or blank: indexing the first
 * character of an empty string throws, and a sidebar that crashes on an
 * account with no display name takes the whole dashboard with it.
 */
function initial(user: { fullName?: string; username?: string } | null): string {
  const name = (user?.fullName || user?.username || '').trim();
  return name ? name[0].toUpperCase() : '?';
}

export default function Sidebar() {
  const pathname = usePathname();
  const { user, hasPermission } = useAuth();
  const { t } = useLocale();
  const [collapsed, setCollapsed] = useState(false);
  const [expanded, setExpanded] = useState<string[]>(DEFAULT_EXPANDED);
  const translatedLabel = (label: string) => {
    const key = NAV_TRANSLATIONS[label];
    return key ? t(key) : label;
  };

  /**
   * Visible when the user holds at least one of the required permissions.
   * Delegates to `hasPermission`, which grants everything to SUPER_ADMIN, so the
   * backend stays the single source of truth for who may see what.
   */
  const canSee = (anyOf?: string[]) => !anyOf?.length || anyOf.some(permission => hasPermission(permission));
  const visibleChildren = (item: NavItem): NavChild[] =>
    item.children?.filter(child => canSee(child.anyOf)) ?? [];
  const toggleExpanded = (label: string) =>
    setExpanded(prev => prev.includes(label) ? prev.filter(l => l !== label) : [...prev, label]);

  /**
   * The one entry that represents the current page, or null.
   *
   * <p>A plain prefix test lights up every ancestor: on `/inventory/movements`
   * both "Stock Overview" (`/inventory`) and "Stock Movements"
   * (`/inventory/movements`) matched, so two entries appeared selected at once
   * and neither looked wrong on its own. Only the longest match is the page you
   * are actually on, so that is the only one that gets highlighted.
   *
   * <p>Computed once per render rather than inside `isActive`, since answering
   * "which entry wins" for each candidate in turn would give the same answer
   * every time.
   */
  const activeHref = (() => {
    const hrefs = [
      ...navItems.flatMap(item => [item.href, ...(item.children ?? []).map(c => c.href)]),
    ].filter((href): href is string => Boolean(href));

    return hrefs
      .filter(href => pathname === href || pathname.startsWith(href + '/'))
      .sort((a, b) => b.length - a.length)[0] ?? null;
  })();

  const isActive = (href: string) => activeHref === href;

  return (
    <aside className={cn(
      'fixed left-0 top-0 z-40 flex flex-col bg-gray-900 text-gray-100 h-screen transition-all duration-300',
      collapsed ? 'w-16' : 'w-64'
    )}>
      {/* Logo */}
      <div className="flex items-center justify-between px-4 py-4 border-b border-gray-700/60 shrink-0">
        {!collapsed && (
          <div className="flex items-center gap-2.5">
            <div className="w-8 h-8 bg-blue-600 rounded-lg flex items-center justify-center">
              <Package size={16} className="text-white" />
            </div>
            <span className="text-base font-bold text-white tracking-tight">StockFlow</span>
          </div>
        )}
        <button
          onClick={() => setCollapsed(c => !c)}
          className={cn(
            'p-1.5 rounded-lg text-gray-500 hover:text-white hover:bg-gray-700 transition-colors',
            collapsed && 'mx-auto'
          )}
        >
          {collapsed ? <Menu size={18} /> : <X size={18} />}
        </button>
      </div>

      {/* Nav */}
      <nav className="flex-1 py-3 overflow-y-auto scrollbar-hide">
        <ul className="space-y-0.5 px-2">
          {navItems.map(item => {
            if (!canSee(item.anyOf)) return null;

            if (item.children) {
              // A group whose children are all hidden must not render as an empty
              // clickable header that expands to nothing.
              const children = visibleChildren(item);
              if (children.length === 0) return null;

              const isExp = expanded.includes(item.label);
              const childActive = children.some(c => isActive(c.href));
              return (
                <li key={item.label}>
                  <button
                    onClick={() => !collapsed && toggleExpanded(item.label)}
                    title={collapsed ? translatedLabel(item.label) : undefined}
                    className={cn(
                      'w-full flex items-center gap-3 px-3 py-2 rounded-lg text-sm font-medium transition-colors',
                      childActive ? 'bg-blue-600/15 text-blue-300' : 'text-gray-500 hover:text-white hover:bg-gray-700/60',
                      collapsed && 'justify-center'
                    )}
                  >
                    {item.icon}
                    {!collapsed && (
                      <>
                        <span className="flex-1 text-left">{translatedLabel(item.label)}</span>
                        {isExp ? <ChevronDown size={13} /> : <ChevronRight size={13} />}
                      </>
                    )}
                  </button>
                  {!collapsed && isExp && (
                    <ul className="mt-0.5 ml-6 space-y-0.5 border-l border-gray-700/40 pl-3">
                      {children.map(child => {
                        const active = isActive(child.href);
                        return (
                          <li key={child.href}>
                            <Link
                              href={child.href}
                              className={cn(
                                'block px-3 py-1.5 rounded-lg text-xs transition-colors',
                                active ? 'bg-blue-600 text-white font-semibold' : 'text-gray-500 hover:text-white hover:bg-gray-700/50'
                              )}
                            >
                              {translatedLabel(child.label)}
                            </Link>
                          </li>
                        );
                      })}
                    </ul>
                  )}
                </li>
              );
            }

            const active = isActive(item.href!);
            return (
              <li key={item.href}>
                <Link
                  href={item.href!}
                  title={collapsed ? translatedLabel(item.label) : undefined}
                  className={cn(
                    'flex items-center gap-3 px-3 py-2 rounded-lg text-sm font-medium transition-colors',
                    active ? 'bg-blue-600 text-white' : 'text-gray-500 hover:text-white hover:bg-gray-700/60',
                    collapsed && 'justify-center'
                  )}
                >
                  {item.icon}
                  {!collapsed && <span>{translatedLabel(item.label)}</span>}
                </Link>
              </li>
            );
          })}
        </ul>
      </nav>

      {/* User footer */}
      {user && (
        <div className={cn('px-3 py-3 border-t border-gray-700/60 shrink-0', collapsed && 'flex justify-center')}>
          {collapsed ? (
            <div className="w-8 h-8 bg-blue-600 rounded-full flex items-center justify-center text-xs font-bold text-white">
              {initial(user)}
            </div>
          ) : (
            <div className="flex items-center gap-2.5">
              <div className="w-8 h-8 bg-blue-600 rounded-full flex items-center justify-center text-xs font-bold text-white shrink-0">
                {initial(user)}
              </div>
              <div className="min-w-0">
                <p className="text-xs font-semibold text-white truncate">{user.fullName || user.username}</p>
                <p className="text-xs text-gray-500 truncate">{getDisplayLabel(user.role, t)}</p>
              </div>
            </div>
          )}
        </div>
      )}
    </aside>
  );
}
