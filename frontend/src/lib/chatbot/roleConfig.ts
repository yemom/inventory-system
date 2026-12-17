import type { AuthUser, Role } from '@/lib/auth/AuthProvider';

export type ChatbotMode = 'staff' | 'customer' | 'restricted';

export interface RoleQuickLink {
  label: string;
  href: string;
  anyOf?: string[];
}

export interface RoleChatProfile {
  title: string;
  subtitle: string;
  badgeLabel: string;
  badgeVariant: 'default' | 'info' | 'success' | 'warning';
  placeholder: string;
  quickLinks: RoleQuickLink[];
}

/** Questions a member of staff might ask, and what each needs. */
export const STAFF_SUGGESTIONS: Array<{
  question: string;
  anyOf: string[];
}> = [
  {
    question: 'What was our net profit this month?',
    anyOf: ['PROFIT_LOSS_READ'],
  },
  {
    question: 'Compare sales this month with last month.',
    anyOf: ['FINANCIAL_REPORT_VIEW'],
  },
  {
    question: 'What were today\u2019s cash inflows and outflows?',
    anyOf: ['FINANCIAL_REPORT_VIEW'],
  },
  {
    question: 'Show purchases and supplier payments that remain outstanding.',
    anyOf: ['PAYABLE_READ'],
  },
  {
    question: 'Which customers have outstanding balances?',
    anyOf: ['RECEIVABLE_READ'],
  },
  {
    question: 'Which products are likely to run out in the next seven days?',
    anyOf: ['INVENTORY_READ'],
  },
  {
    question: 'Which products are selling slowly?',
    anyOf: ['INVENTORY_READ'],
  },
  {
    question: 'What is our inventory worth at cost?',
    anyOf: ['INVENTORY_VALUE_VIEW'],
  },
  {
    question: 'Which warehouse has the most stock discrepancies?',
    anyOf: ['STOCK_MOVEMENT_READ', 'INVENTORY_READ'],
  },
  {
    question: 'Do you sell anything like a phone charger?',
    anyOf: ['PRODUCT_READ', 'INVENTORY_READ'],
  },
];

/** What a shopper can ask about. No permission needed: the session is the scope. */
export const CUSTOMER_SUGGESTIONS = [
  'What phones do you sell?',
  'Do you have any phone chargers in stock?',
  'Where is my order SO-000123?',
  'Show my recent orders.',
  'How do I return something?',
  'How can I pay?',
  'I would like to speak to someone.',
];

/** Reporting windows, so a question covers the window the reader meant. */
export const PERIODS = [
  { key: 'today', label: 'Today' },
  { key: 'week', label: 'Last 7 days' },
  { key: 'month', label: 'This month' },
  { key: 'lastMonth', label: 'Last month' },
  { key: 'all', label: 'All recorded' },
] as const;

export type PeriodKey = (typeof PERIODS)[number]['key'];

/** The ISO dates a preset covers. */
export function periodRange(key: PeriodKey): { from?: string; to?: string } {
  const today = new Date();
  const iso = (date: Date) => date.toISOString().slice(0, 10);
  switch (key) {
    case 'today':
      return { from: iso(today), to: iso(today) };
    case 'week':
      return {
        from: iso(new Date(today.getTime() - 6 * 86_400_000)),
        to: iso(today),
      };
    case 'month':
      return {
        from: iso(new Date(today.getFullYear(), today.getMonth(), 1)),
        to: iso(today),
      };
    case 'lastMonth': {
      const first = new Date(today.getFullYear(), today.getMonth() - 1, 1);
      return {
        from: iso(first),
        to: iso(new Date(today.getFullYear(), today.getMonth(), 0)),
      };
    }
    case 'all':
      return {};
  }
}

/**
 * Picks the chatbot channel for the current user state.
 *
 * - Unauthenticated visitors open the Customer Support assistant.
 * - Authenticated staff holding `AI_ASSISTANT_USE` open the Staff AI Assistant.
 * - Authenticated staff without `AI_ASSISTANT_USE` (e.g. Cashier, Inventory Staff)
 *   open the role-restricted assistant view instead of firing 403 requests.
 */
export function resolveChatbotMode(
  user: AuthUser | null,
  hasPermission: (permission: string) => boolean,
): ChatbotMode {
  if (!user) return 'customer';
  return hasPermission('AI_ASSISTANT_USE') ? 'staff' : 'restricted';
}

const ROLE_PROFILES: Record<Role, RoleChatProfile> = {
  SUPER_ADMIN: {
    title: 'Admin AI Assistant',
    subtitle: 'Full-scope read-only insights across sales, profit, inventory & finance.',
    badgeLabel: 'Super Admin',
    badgeVariant: 'info',
    placeholder: 'Ask about profit, sales, stock, payables, receivables…',
    quickLinks: [
      { label: 'Full Assistant', href: '/assistant', anyOf: ['AI_ASSISTANT_USE'] },
      { label: 'Dashboard', href: '/dashboard', anyOf: ['DASHBOARD_VIEW'] },
    ],
  },
  MANAGER: {
    title: 'Manager AI Assistant',
    subtitle: 'Operational & financial insights from live records.',
    badgeLabel: 'Manager',
    badgeVariant: 'info',
    placeholder: 'Ask about profit, sales, stockouts, suppliers or customers…',
    quickLinks: [
      { label: 'Full Assistant', href: '/assistant', anyOf: ['AI_ASSISTANT_USE'] },
      { label: 'Financial Reports', href: '/reports/financial', anyOf: ['FINANCIAL_REPORT_VIEW'] },
    ],
  },
  SUPERVISOR: {
    title: 'Supervisor AI Assistant',
    subtitle: 'Stock levels, stockout risks, slow-moving items & sales lookup.',
    badgeLabel: 'Supervisor',
    badgeVariant: 'success',
    placeholder: 'Ask about stockouts, slow-moving stock, products or orders…',
    quickLinks: [
      { label: 'Full Assistant', href: '/assistant', anyOf: ['AI_ASSISTANT_USE'] },
      { label: 'Sales Approvals', href: '/sales/approvals', anyOf: ['SALE_VOID_APPROVE', 'SALE_REFUND_APPROVE'] },
    ],
  },
  ACCOUNTANT: {
    title: 'Accountant AI Assistant',
    subtitle: 'Profit & loss, cash flow, payables, receivables & inventory valuation.',
    badgeLabel: 'Accountant',
    badgeVariant: 'info',
    placeholder: 'Ask about net profit, cash flow, payables, receivables or valuation…',
    quickLinks: [
      { label: 'Full Assistant', href: '/assistant', anyOf: ['AI_ASSISTANT_USE'] },
      { label: 'Accountant Desk', href: '/accountant', anyOf: ['ACCOUNTING_VIEW'] },
    ],
  },
  CASHIER: {
    title: 'Cashier Assistant',
    subtitle: 'Answers from live records scoped to your role permissions.',
    badgeLabel: 'Cashier',
    badgeVariant: 'info',
    placeholder: 'Ask about products, your sales or stock at the till…',
    quickLinks: [
      { label: 'Full Assistant', href: '/assistant', anyOf: ['AI_ASSISTANT_USE'] },
      { label: 'New Sale / POS', href: '/sales/pos', anyOf: ['SALE_CREATE'] },
      { label: 'Sales Orders', href: '/sales', anyOf: ['SALE_READ'] },
      { label: 'Customers', href: '/customers', anyOf: ['CUSTOMER_READ', 'CUSTOMER_CREATE'] },
    ],
  },
  HR: {
    title: 'HR Assistant',
    subtitle: 'Workforce, payroll and leave insights from live records.',
    badgeLabel: 'Human Resources',
    badgeVariant: 'success',
    placeholder: 'Ask about payroll, leave, attendance or staff…',
    quickLinks: [
      { label: 'Full Assistant', href: '/assistant', anyOf: ['AI_ASSISTANT_USE'] },
      { label: 'Human Resources', href: '/hr', anyOf: ['STAFF_VIEW', 'USER_READ', 'PAYROLL_SUMMARY_VIEW'] },
      { label: 'Payroll', href: '/payroll', anyOf: ['PAYROLL_SUMMARY_VIEW'] },
    ],
  },
  MANUFACTURING: {
    title: 'Manufacturing Assistant',
    subtitle: 'Production orders, bills of materials and component stock.',
    badgeLabel: 'Manufacturing',
    badgeVariant: 'info',
    placeholder: 'Ask about production, BOMs or component stock…',
    quickLinks: [
      { label: 'Full Assistant', href: '/assistant', anyOf: ['AI_ASSISTANT_USE'] },
      { label: 'Manufacturing', href: '/manufacturing', anyOf: ['INVENTORY_READ'] },
      { label: 'Stock Overview', href: '/inventory', anyOf: ['INVENTORY_READ'] },
    ],
  },
  INVENTORY_STAFF: {
    title: 'Inventory Assistant',
    subtitle: 'Staff AI Assistant is restricted for Inventory Staff; jump to your stock workflows.',
    badgeLabel: 'Inventory Staff',
    badgeVariant: 'warning',
    placeholder: 'Ask about stock or warehouse movements…',
    quickLinks: [
      { label: 'Stock Overview', href: '/inventory', anyOf: ['INVENTORY_READ'] },
      { label: 'Adjustments', href: '/inventory/adjustments', anyOf: ['INVENTORY_ADJUST'] },
      { label: 'Transfers', href: '/inventory/transfers', anyOf: ['INVENTORY_TRANSFER'] },
      { label: 'Inventory Report', href: '/reports/inventory', anyOf: ['LOW_STOCK_REPORT_VIEW', 'INVENTORY_READ'] },
    ],
  },
  STOREKEEPER: {
    title: 'Storekeeper Assistant',
    subtitle: 'Staff AI Assistant is restricted for Storekeepers; jump to your stock workflows.',
    badgeLabel: 'Storekeeper',
    badgeVariant: 'warning',
    placeholder: 'Ask about stock or warehouse movements…',
    quickLinks: [
      { label: 'Stock Overview', href: '/inventory', anyOf: ['INVENTORY_READ'] },
      { label: 'Adjustments', href: '/inventory/adjustments', anyOf: ['INVENTORY_ADJUST'] },
      { label: 'Transfers', href: '/inventory/transfers', anyOf: ['INVENTORY_TRANSFER'] },
    ],
  },
};

const CUSTOMER_PROFILE: RoleChatProfile = {
  title: 'StockFlow Support',
  subtitle: 'Ask about products, your orders, returns and payments.',
  badgeLabel: 'Customer Support',
  badgeVariant: 'success',
  placeholder: 'Ask about a product or your order…',
  quickLinks: [
    { label: 'Full Support Page', href: '/support' },
  ],
};

/** Returns the UI profile matching the user's role (or Customer Support when signed out). */
export function getRoleChatProfile(
  user: AuthUser | null,
  hasPermission: (permission: string) => boolean,
): RoleChatProfile {
  if (!user) return CUSTOMER_PROFILE;
  const base = ROLE_PROFILES[user.role] ?? {
    title: 'Staff AI Assistant',
    subtitle: 'Answers from live records scoped to your role.',
    badgeLabel: user.role,
    badgeVariant: 'default' as const,
    placeholder: 'Ask about sales, profit, stock or balances…',
    quickLinks: [
      { label: 'Full Assistant', href: '/assistant', anyOf: ['AI_ASSISTANT_USE'] },
    ],
  };

  // If a role without default AI_ASSISTANT_USE (e.g. CASHIER) was granted it dynamically,
  // update the subtitle so it matches their real capability.
  if (
    (user.role === 'CASHIER' || user.role === 'INVENTORY_STAFF' || user.role === 'STOREKEEPER') &&
    hasPermission('AI_ASSISTANT_USE')
  ) {
    return {
      ...base,
      subtitle: 'Answers from live records scoped to your role permissions.',
      badgeVariant: 'info',
      quickLinks: [
        { label: 'Full Assistant', href: '/assistant', anyOf: ['AI_ASSISTANT_USE'] },
        ...base.quickLinks,
      ],
    };
  }

  return base;
}

/** Filters suggestion chips to those the caller has permission to ask. */
export function staffSuggestionsFor(
  hasPermission: (permission: string) => boolean,
): string[] {
  return STAFF_SUGGESTIONS.filter((suggestion) =>
    suggestion.anyOf.some((permission) => hasPermission(permission)),
  ).map((suggestion) => suggestion.question);
}
