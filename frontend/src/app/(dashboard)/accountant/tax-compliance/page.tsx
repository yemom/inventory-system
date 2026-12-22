'use client';
import { useLocale } from '@/i18n';

import React, { useState, useEffect, useCallback } from 'react';
import {
  TrendingUp, TrendingDown, DollarSign, Shield, AlertTriangle,
  RefreshCw, ExternalLink, Calendar, CheckCircle2, ChevronRight,
} from 'lucide-react';
import Link from 'next/link';
import PageHeader from '@/components/ui/PageHeader';
import { taxApi, type TaxSummary } from '@/lib/api/taxApi';
import { complianceApi } from '@/lib/api/complianceApi';
import { useAuth } from '@/lib/auth/AuthProvider';

const ETB = (n: number) =>
  new Intl.NumberFormat('en-ET', { style: 'currency', currency: 'ETB', minimumFractionDigits: 2 }).format(n);

export default function AccountantTaxCompliancePage() {
  const { t } = useLocale();
  const { hasPermission } = useAuth();
  const canView = hasPermission('TAX_DASHBOARD_VIEW') || hasPermission('ACCOUNTING_VIEW') || hasPermission('SUPER_ADMIN');

  const currentYear = new Date().getFullYear();
  const currentMonthStr = `${currentYear}-${String(new Date().getMonth() + 1).padStart(2, '0')}`;
  const [selectedPeriod, setSelectedPeriod] = useState(currentMonthStr);
  const [taxSummary, setTaxSummary] = useState<TaxSummary | null>(null);
  const [complianceScore, setComplianceScore] = useState<number | null>(null);
  const [pendingFilings, setPendingFilings] = useState<number>(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const fetchData = useCallback(async (period: string) => {
    setLoading(true);
    setError(null);
    try {
      const [taxRes, compOverview] = await Promise.allSettled([
        taxApi.summary(period),
        complianceApi.summary(period),
      ]);

      if (taxRes.status === 'fulfilled' && taxRes.value) {
        setTaxSummary(taxRes.value);
      } else if (taxRes.status === 'rejected') {
        throw taxRes.reason;
      }
      if (compOverview.status === 'fulfilled' && compOverview.value) {
        setComplianceScore(compOverview.value.complianceScore ?? null);
        setPendingFilings(compOverview.value.totalFindingsCount ?? 0);
      } else if (compOverview.status === 'rejected') {
        setError(`Compliance findings unavailable: ${(compOverview.reason as Error)?.message ?? 'request failed'}`);
      }
    } catch (e: unknown) {
      const msg = (e as { message?: string })?.message ?? 'Failed to load tax and compliance data';
      setError(msg);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (canView) {
      fetchData(selectedPeriod);
    }
  }, [selectedPeriod, canView, fetchData]);

  if (!canView) {
    return (
      <div className="p-8 text-center text-gray-500">
        <Shield className="mx-auto mb-2 text-amber-500" size={40} />
        <p className="text-lg font-semibold">{t('accounting.accessRestricted')}</p>
        <p className="mt-1 text-sm">{t('accounting.youNeedTaxDashboardView')}</p>
      </div>
    );
  }

  const now = new Date();
  const periodAnchor = new Date(now.getFullYear(), now.getMonth(), 1);
  const periodOptions = Array.from({ length: 12 }, (_, i) => {
    const d = new Date(periodAnchor);
    d.setMonth(d.getMonth() - i);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
  });

  return (
    <div className="space-y-6 p-6">
      <PageHeader
        title={t('accounting.taxComplianceHub')}
        subtitle={t('accounting.ethiopianVatTurnoverTaxWithholding')}
        actions={
          <div className="flex items-center gap-3">
            <select
              value={selectedPeriod}
              onChange={e => setSelectedPeriod(e.target.value)}
              className="rounded-lg border border-gray-300 bg-white px-3 py-1.5 text-sm dark:border-gray-600 dark:bg-gray-700 dark:text-gray-200"
            >
              {periodOptions.map(p => <option key={p} value={p}>{p}</option>)}
            </select>
            <button
              onClick={() => fetchData(selectedPeriod)}
              disabled={loading}
              className="flex items-center gap-1.5 rounded-lg border border-gray-300 bg-white px-3 py-1.5 text-sm hover:bg-gray-50 disabled:opacity-50 dark:border-gray-600 dark:bg-gray-700"
            >
              <RefreshCw size={14} className={loading ? 'animate-spin' : ''} />
              {t('accounting.refresh')} </button>
          </div>
        }
      />

      {error && (
        <div className="rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-700">
          <AlertTriangle className="mr-2 inline" size={16} />{error}
        </div>
      )}

      {/* KPI Cards */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm dark:border-gray-700 dark:bg-gray-800">
          <div className="flex items-center justify-between">
            <span className="text-xs font-medium text-gray-500">{t('accounting.outputVatSales')}</span>
            <span className="rounded-full bg-red-50 p-2 text-red-600 dark:bg-red-950/40"><TrendingUp size={16} /></span>
          </div>
          <p className="mt-2 text-2xl font-bold text-gray-900 dark:text-gray-100">{ETB(taxSummary?.outputVat ?? 0)}</p>
          <p className="mt-1 text-xs text-gray-500">{t('accounting.standard15RateAppliedTo')}</p>
        </div>

        <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm dark:border-gray-700 dark:bg-gray-800">
          <div className="flex items-center justify-between">
            <span className="text-xs font-medium text-gray-500">{t('accounting.inputVatRecoverable')}</span>
            <span className="rounded-full bg-emerald-50 p-2 text-emerald-600 dark:bg-emerald-950/40"><TrendingDown size={16} /></span>
          </div>
          <p className="mt-2 text-2xl font-bold text-gray-900 dark:text-gray-100">{ETB(taxSummary?.eligibleInputVat ?? 0)}</p>
          <p className="mt-1 text-xs text-gray-500">{t('accounting.verifiedPurchasesWithTaxInvoices')}</p>
        </div>

        <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm dark:border-gray-700 dark:bg-gray-800">
          <div className="flex items-center justify-between">
            <span className="text-xs font-medium text-gray-500">{t('accounting.netVatLiability')}</span>
            <span className="rounded-full bg-amber-50 p-2 text-amber-600 dark:bg-amber-950/40"><DollarSign size={16} /></span>
          </div>
          <p className={`mt-2 text-2xl font-bold ${(taxSummary?.estimatedNetVat ?? 0) > 0 ? 'text-amber-600 dark:text-amber-400' : 'text-gray-900 dark:text-gray-100'}`}>
            {ETB(taxSummary?.estimatedNetVat ?? 0)}
          </p>
          <p className="mt-1 text-xs text-gray-500">
            {(taxSummary?.estimatedNetVat ?? 0) > 0 ? 'Due to ERCA by the 30th' : 'Credit position carry-forward'}
          </p>
        </div>

        <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm dark:border-gray-700 dark:bg-gray-800">
          <div className="flex items-center justify-between">
            <span className="text-xs font-medium text-gray-500">{t('accounting.complianceHealthScore')}</span>
            <span className="rounded-full bg-blue-50 p-2 text-blue-600 dark:bg-blue-950/40"><Shield size={16} /></span>
          </div>
          <p className="mt-2 text-2xl font-bold text-blue-600 dark:text-blue-400">
            {complianceScore !== null ? `${complianceScore}%` : '100%'}
          </p>
          <p className="mt-1 text-xs text-gray-500">{pendingFilings} {t('accounting.pendingComplianceActionS')}</p>
        </div>
      </div>

      {/* Direct Workspace Action Cards */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Link
          href="/tax"
          className="group rounded-2xl border border-gray-200 bg-white p-5 shadow-sm transition hover:border-blue-300 hover:shadow-md dark:border-gray-700 dark:bg-gray-800"
        >
          <div className="flex items-center justify-between">
            <h3 className="font-semibold text-gray-900 group-hover:text-blue-600 dark:text-gray-100">{t('navigation.taxManagement')}</h3>
            <ExternalLink size={16} className="text-gray-500 group-hover:text-blue-600" />
          </div>
          <p className="mt-2 text-xs text-gray-500 dark:text-gray-500">
            {t('accounting.logTaxPaymentsFileReturns')} </p>
          <span className="mt-4 inline-flex items-center gap-1 text-xs font-semibold text-blue-600 dark:text-blue-400">
            {t('accounting.openTaxManager')} <ChevronRight size={14} />
          </span>
        </Link>

        <Link
          href="/reports/tax"
          className="group rounded-2xl border border-gray-200 bg-white p-5 shadow-sm transition hover:border-blue-300 hover:shadow-md dark:border-gray-700 dark:bg-gray-800"
        >
          <div className="flex items-center justify-between">
            <h3 className="font-semibold text-gray-900 group-hover:text-blue-600 dark:text-gray-100">{t('accounting.monthlyTaxReports')}</h3>
            <ExternalLink size={16} className="text-gray-500 group-hover:text-blue-600" />
          </div>
          <p className="mt-2 text-xs text-gray-500 dark:text-gray-500">
            {t('accounting.generateMonthlyAndAnnualVat')} </p>
          <span className="mt-4 inline-flex items-center gap-1 text-xs font-semibold text-blue-600 dark:text-blue-400">
            {t('accounting.viewTaxReports')} <ChevronRight size={14} />
          </span>
        </Link>

        <Link
          href="/tax/rules"
          className="group rounded-2xl border border-gray-200 bg-white p-5 shadow-sm transition hover:border-blue-300 hover:shadow-md dark:border-gray-700 dark:bg-gray-800"
        >
          <div className="flex items-center justify-between">
            <h3 className="font-semibold text-gray-900 group-hover:text-blue-600 dark:text-gray-100">{t('accounting.taxRulesRates')}</h3>
            <ExternalLink size={16} className="text-gray-500 group-hover:text-blue-600" />
          </div>
          <p className="mt-2 text-xs text-gray-500 dark:text-gray-500">
            {t('accounting.configureErcaStandardVat15')} </p>
          <span className="mt-4 inline-flex items-center gap-1 text-xs font-semibold text-blue-600 dark:text-blue-400">
            {t('accounting.manageRules')} <ChevronRight size={14} />
          </span>
        </Link>

        <Link
          href="/compliance"
          className="group rounded-2xl border border-gray-200 bg-white p-5 shadow-sm transition hover:border-blue-300 hover:shadow-md dark:border-gray-700 dark:bg-gray-800"
        >
          <div className="flex items-center justify-between">
            <h3 className="font-semibold text-gray-900 group-hover:text-blue-600 dark:text-gray-100">{t('accounting.aiComplianceCenter')}</h3>
            <ExternalLink size={16} className="text-gray-500 group-hover:text-blue-600" />
          </div>
          <p className="mt-2 text-xs text-gray-500 dark:text-gray-500">
            {t('accounting.auditLogsAutomatedComplianceHealth')} </p>
          <span className="mt-4 inline-flex items-center gap-1 text-xs font-semibold text-blue-600 dark:text-blue-400">
            {t('accounting.openCompliance')} <ChevronRight size={14} />
          </span>
        </Link>
      </div>

      {/* Statutory Calendar & Requirements */}
      <div className="rounded-xl border border-gray-200 bg-white p-5 shadow-sm dark:border-gray-700 dark:bg-gray-800">
        <h3 className="flex items-center gap-2 text-sm font-semibold text-gray-900 dark:text-gray-100">
          <Calendar size={16} className="text-blue-600 dark:text-blue-400" />
          {t('accounting.ethiopianRevenueAndCustomsAuthority')} </h3>
        <div className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-3">
          <div className="rounded-lg border border-gray-100 bg-gray-50 p-4 dark:border-gray-700 dark:bg-gray-900/50">
            <p className="text-xs font-semibold uppercase text-gray-500">{t('accounting.valueAddedTaxVat')}</p>
            <p className="mt-1 text-sm font-bold text-gray-900 dark:text-gray-100">{t('accounting.k30thOfEveryMonth')}</p>
            <p className="mt-1 text-xs text-gray-500">
              {t('accounting.proclamationNo2852002Reconcile')} </p>
          </div>
          <div className="rounded-lg border border-gray-100 bg-gray-50 p-4 dark:border-gray-700 dark:bg-gray-900/50">
            <p className="text-xs font-semibold uppercase text-gray-500">{t('accounting.employmentIncomeTaxPension')}</p>
            <p className="mt-1 text-sm font-bold text-gray-900 dark:text-gray-100">{t('accounting.k30thOfEveryMonth')}</p>
            <p className="mt-1 text-xs text-gray-500">
              {t('accounting.proclamationsNo9792016And')} </p>
          </div>
          <div className="rounded-lg border border-gray-100 bg-gray-50 p-4 dark:border-gray-700 dark:bg-gray-900/50">
            <p className="text-xs font-semibold uppercase text-gray-500">{t('accounting.annualBusinessProfitTax')}</p>
            <p className="mt-1 text-sm font-bold text-gray-900 dark:text-gray-100">{t('accounting.hamle30August6Sene')}</p>
            <p className="mt-1 text-xs text-gray-500">
              {t('accounting.categoryABTaxpayersAnnual')} </p>
          </div>
        </div>
      </div>
    </div>
  );
}
