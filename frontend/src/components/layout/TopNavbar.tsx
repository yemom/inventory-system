'use client';
import React, { useState, useEffect } from 'react';
import { Bell, Moon, Sun, LogOut, ChevronDown } from 'lucide-react';
import { useAuth } from '@/lib/auth/AuthProvider';
import { usePathname } from 'next/navigation';
import apiClient, { BRANCH_CHANGED_EVENT } from '@/lib/api/apiClient';
import { useLocale } from '@/i18n';
import { getDisplayLabel } from '@/i18n';
import LanguageSelector from '@/components/layout/LanguageSelector';

interface BranchOption {
  id: string;
  code: string;
  name: string;
  active: boolean;
}

function useTheme() {
  const [dark, setDark] = useState(false);
  useEffect(() => {
    setDark(document.documentElement.classList.contains('dark'));
  }, []);
  const toggle = () => {
    document.documentElement.classList.toggle('dark');
    setDark(d => !d);
  };
  return { dark, toggle };
}

function breadcrumbs(pathname: string, translate: (key: string) => string) {
  const segments = pathname.split('/').filter(Boolean);
  const routeNames: Record<string, string> = {
    dashboard: 'navigation.dashboard',
    products: 'navigation.products',
    categories: 'navigation.categories',
    inventory: 'navigation.inventory',
    movements: 'navigation.stockMovements',
    adjustments: 'navigation.adjustments',
    approvals: 'navigation.approvals',
    warehouses: 'navigation.warehouses',
    transfers: 'navigation.transfers',
    sales: 'navigation.sales',
    pos: 'navigation.newSalePos',
    customers: 'navigation.customers',
    purchases: 'navigation.purchases',
    suppliers: 'navigation.suppliers',
    hr: 'navigation.humanResources',
    crm: 'navigation.crm',
    manufacturing: 'navigation.manufacturing',
    finance: 'navigation.finance',
    payments: 'navigation.payments',
    expenses: 'navigation.expenses',
    receivables: 'navigation.receivables',
    payables: 'navigation.payables',
    accounting: 'navigation.accounting',
    reports: 'navigation.reports',
    compliance: 'navigation.compliance',
    tax: 'navigation.taxManagement',
    payroll: 'navigation.payrollManagement',
    assistant: 'navigation.assistant',
    intelligence: 'navigation.intelligence',
    staff: 'navigation.staffManagement',
    'audit-logs': 'navigation.auditLogs',
    settings: 'navigation.settings',
  };
  return segments.map(s => routeNames[s] ? translate(routeNames[s]) : s.charAt(0).toUpperCase() + s.slice(1).replace(/-/g, ' '));
}

const ROLE_COLORS: Record<string, string> = {
  SUPER_ADMIN: 'bg-purple-100 text-purple-700 dark:bg-purple-900/40 dark:text-purple-300',
  ADMIN: 'bg-purple-100 text-purple-700 dark:bg-purple-900/40 dark:text-purple-300',
  MANAGER: 'bg-blue-100 text-blue-700 dark:bg-blue-900/40 dark:text-blue-300',
  STOREKEEPER: 'bg-emerald-100 text-emerald-700 dark:bg-emerald-900/40 dark:text-emerald-300',
  CASHIER: 'bg-amber-100 text-amber-700 dark:bg-amber-900/40 dark:text-amber-300',
  ACCOUNTANT: 'bg-cyan-100 text-cyan-700 dark:bg-cyan-900/40 dark:text-cyan-300',
};

export default function TopNavbar() {
  const { user, logout } = useAuth();
  const { t } = useLocale();
  const pathname = usePathname();
  const { dark, toggle } = useTheme();
  const crumbs = breadcrumbs(pathname, t);
  const [branches, setBranches] = useState<BranchOption[]>([]);
  const [selectedBranchId, setSelectedBranchId] = useState('');

  useEffect(() => {
    if (!user || user.role !== 'SUPER_ADMIN') return;
    let active = true;
    const loadBranches = async () => {
      const storageKey = `stockflow_branch_${user.id}`;
      try {
        const { data } = await apiClient.get<BranchOption[]>('/organizations/branches');
        if (!active || !Array.isArray(data)) return;
        const available = data.filter(branch => branch.active);
        setBranches(available);
        const saved = localStorage.getItem(storageKey);
        if (available.length === 0) {
          if (saved) localStorage.removeItem(storageKey);
          setSelectedBranchId('');
          return;
        }
        const initial = available.some(branch => branch.id === saved)
          ? saved!
          : available.find(branch => branch.code === 'MAIN')?.id ?? available[0]?.id ?? '';
        setSelectedBranchId(initial);
        if (initial && initial !== saved) {
          localStorage.setItem(storageKey, initial);
          window.dispatchEvent(new CustomEvent(BRANCH_CHANGED_EVENT, { detail: { branchId: initial } }));
        }
      } catch (err: unknown) {
        const status = (err as { response?: { status?: number } })?.response?.status;
        if (status === 403 && localStorage.getItem(storageKey)) {
          // Stale or disabled branch selection in localStorage; clear and retry once.
          localStorage.removeItem(storageKey);
          try {
            const { data } = await apiClient.get<BranchOption[]>('/organizations/branches');
            if (!active || !Array.isArray(data)) return;
            const available = data.filter(branch => branch.active);
            setBranches(available);
            const initial = available.find(branch => branch.code === 'MAIN')?.id ?? available[0]?.id ?? '';
            setSelectedBranchId(initial);
            if (initial) {
              localStorage.setItem(storageKey, initial);
              window.dispatchEvent(new CustomEvent(BRANCH_CHANGED_EVENT, { detail: { branchId: initial } }));
            }
            return;
          } catch {
            // Fall through to empty list.
          }
        }
        if (active) setBranches([]);
      }
    };
    void loadBranches();
    const syncBranch = (event: Event) => {
      const next = (event as CustomEvent<{ branchId?: string }>).detail?.branchId;
      if (next) setSelectedBranchId(next);
    };
    window.addEventListener(BRANCH_CHANGED_EVENT, syncBranch);
    return () => {
      active = false;
      window.removeEventListener(BRANCH_CHANGED_EVENT, syncBranch);
    };
  }, [user]);

  return (
    <header className="sticky top-0 z-30 h-14 bg-white dark:bg-gray-800 border-b border-gray-200 dark:border-gray-700 flex items-center justify-between px-6 shrink-0">
      {/* Breadcrumbs */}
      <nav aria-label={t('common.breadcrumb')} className="flex items-center gap-1.5 text-sm">
        <span className="text-gray-500 dark:text-gray-500">StockFlow</span>
        {crumbs.map((crumb, i) => (
          <React.Fragment key={i}>
            <span className="text-gray-300 dark:text-gray-600">/</span>
            <span className={i === crumbs.length - 1 ? 'text-gray-900 dark:text-gray-100 font-semibold' : 'text-gray-500 dark:text-gray-500'}>
              {crumb}
            </span>
          </React.Fragment>
        ))}
      </nav>

      {/* Right actions */}
      <div className="flex items-center gap-2">
        <LanguageSelector />
        {user?.role === 'SUPER_ADMIN' && branches.length > 1 && (
          <label className="flex items-center gap-2 text-xs text-gray-500 dark:text-gray-500">
            <span className="hidden sm:inline">{t('navigation.branch')}</span>
            <select
              aria-label={t('navigation.branch')}
              value={selectedBranchId}
              onChange={event => {
                const branchId = event.target.value;
                setSelectedBranchId(branchId);
                localStorage.setItem(`stockflow_branch_${user.id}`, branchId);
                window.location.reload();
              }}
              className="max-w-44 rounded-md border border-gray-200 bg-white px-2 py-1.5 text-xs text-gray-800 dark:border-gray-600 dark:bg-gray-700 dark:text-gray-100"
            >
              {branches.map(branch => <option key={branch.id} value={branch.id}>{branch.name}</option>)}
            </select>
          </label>
        )}
        {/* Dark mode toggle */}
        <button
          onClick={toggle}
          className="p-2 rounded-lg text-gray-500 hover:text-gray-800 dark:hover:text-gray-100 hover:bg-gray-100 dark:hover:bg-gray-700 transition-colors"
          title={dark ? t('common.switchToLight') : t('common.switchToDark')}
        >
          {dark ? <Sun size={17} /> : <Moon size={17} />}
        </button>

        {/* Notifications. There is no notification service yet, so this is shown
            disabled rather than live-looking: a red badge on a button that does
            nothing reads as "you have alerts" when the truth is "not built". */}
        <button
          disabled
          aria-label={t('notifications.unavailable')}
          title={t('notifications.unavailable')}
          className="relative p-2 rounded-lg text-gray-500 dark:text-gray-500 cursor-not-allowed"
        >
          <Bell size={17} />
          <span className="absolute top-1.5 right-1.5 w-2 h-2 bg-gray-300 rounded-full ring-2 ring-white dark:ring-gray-800 dark:bg-gray-600" />
        </button>

        <div className="h-6 w-px bg-gray-200 dark:bg-gray-700 mx-1" />

        {/* User info */}
        {user && (
          <div className="flex items-center gap-2.5">
            <div className="w-8 h-8 bg-gradient-to-br from-blue-500 to-blue-700 rounded-full flex items-center justify-center text-xs font-bold text-white shadow-sm">
              {(user.fullName || user.username)[0].toUpperCase()}
            </div>
            <div className="hidden md:block">
              <p className="text-xs font-semibold text-gray-800 dark:text-gray-100 leading-tight">{user.fullName || user.username}</p>
              <span className={`text-[10px] font-medium px-1.5 py-0.5 rounded-full ${ROLE_COLORS[user.role] ?? 'bg-gray-100 text-gray-600'}`}>
                {getDisplayLabel(user.role, t)}
              </span>
            </div>
          </div>
        )}

        {/* Logout */}
        <button
          onClick={logout}
          className="p-2 rounded-lg text-gray-500 hover:text-red-600 hover:bg-red-50 dark:hover:bg-red-900/20 transition-colors ml-1"
          title={t('authentication.signOut')}
        >
          <LogOut size={17} />
        </button>
      </div>
    </header>
  );
}
