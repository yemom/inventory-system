'use client';

import React, { useState } from 'react';
import { useQuery, useMutation } from '@tanstack/react-query';
import Link from 'next/link';
import {
  Calculator,
  FileUp,
  Landmark,
  ReceiptText,
  Users,
  WalletCards,
  TrendingUp,
  TrendingDown,
  DollarSign,
  Package,
  ArrowUpRight,
  Calendar,
  Layers,
  Scale,
  Percent,
  CheckCircle,
  Clock,
  ExternalLink,
  BookOpen,
  ShieldCheck
} from 'lucide-react';
import {
  ResponsiveContainer,
  BarChart,
  Bar,
  LineChart,
  Line,
  AreaChart,
  Area,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  Legend
} from 'recharts';
import PageHeader from '@/components/ui/PageHeader';
import Button from '@/components/ui/Button';
import Input from '@/components/ui/Input';
import Select from '@/components/ui/Select';
import StatCard from '@/components/ui/StatCard';
import { Card, CardContent, CardHeader } from '@/components/ui/Card';
import ErrorState from '@/components/ui/ErrorState';
import { financeApi, TaxPayrollFinanceDTO } from '@/lib/api/financeApi';
import { taxApi } from '@/lib/api/taxApi';
import { accountingApi } from '@/lib/api/accountingApi';
import { useLocale } from '@/i18n';

const etbCompact = (v?: number) => {
  if (!v || v === 0) return '0';
  if (Math.abs(v) >= 1_000_000) return `${(v / 1_000_000).toFixed(1)}M`;
  if (Math.abs(v) >= 1_000) return `${(v / 1_000).toFixed(1)}k`;
  return v.toFixed(0);
};

export default function FinanceOverviewPage() {
  const { t, formatCurrency, formatNumber } = useLocale();
  const etb = (v?: number) => formatCurrency(v ?? 0);
  const [selectedPeriod, setSelectedPeriod] = useState<string>('');

  // 1. Fetch Tax, Payroll & Business Intelligence
  const financeQuery = useQuery({
    queryKey: ['finance-intelligence', selectedPeriod],
    queryFn: () => financeApi.getIntelligence(selectedPeriod || undefined),
  });

  // 2. Fetch Accounting Ledger & Reconciliation Status
  const tbQuery = useQuery({
    queryKey: ['finance-accounting-tb'],
    queryFn: () => accountingApi.trialBalance(),
  });
  const reconQuery = useQuery({
    queryKey: ['finance-accounting-recon'],
    queryFn: () => accountingApi.reconciliation(),
  });

  // Receipt Tax Calculator State (Preserved from original page)
  const [amount, setAmount] = useState('');
  const [treatment, setTreatment] = useState('STANDARD');
  const [inclusive, setInclusive] = useState(false);
  const [receipt, setReceipt] = useState<File | null>(null);
  const calculate = useMutation({ mutationFn: taxApi.calculateReceipt });
  const choose = (event: React.ChangeEvent<HTMLInputElement>) => setReceipt(event.target.files?.[0] ?? null);

  if (financeQuery.error) {
    return <ErrorState error={financeQuery.error} />;
  }

  const data = financeQuery.data;
  const tax = data?.taxSummary;
  const payroll = data?.payrollSummary;
  const inventory = data?.inventorySummary;
  const charts = data?.charts;

  return (
    <div className="space-y-8 pb-16">
      {/* Page Header */}
      <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-4">
        <PageHeader
          title={t('finance.dashboardTitle')}
          subtitle={t('finance.dashboardSubtitle')}
        />
        <div className="flex items-center gap-2">
          <div className="flex items-center gap-2 bg-white dark:bg-gray-800 border rounded-lg px-3 py-1.5 text-sm shadow-sm">
            <Calendar className="w-4 h-4 text-gray-500" />
            <input
              type="month"
              className="bg-transparent border-none text-sm focus:outline-none cursor-pointer"
              value={selectedPeriod}
              onChange={(e) => setSelectedPeriod(e.target.value)}
              placeholder={t('finance.allPeriods')}
            />
            {selectedPeriod && (
              <button
                onClick={() => setSelectedPeriod('')}
                className="text-xs text-gray-500 hover:text-gray-600 ml-1"
              >
                {t('finance.reset')}
              </button>
            )}
          </div>
        </div>
      </div>

      {!data ? (
        <div className="p-12 text-center text-sm text-gray-500">
          {t('finance.loadingIntelligence')}
        </div>
      ) : (
        <>
          {/* Top High-level Financial KPIs */}
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <StatCard
              title={t('finance.netSalesRevenue')}
              value={etb(inventory?.netSales)}
              icon={<TrendingUp size={20} />}
              color="emerald"
              changeLabel={t('finance.grossProfitLabel', { amount: etb(inventory?.grossProfit) })}
            />
            <StatCard
              title={t('finance.netProfitPeriod')}
              value={etb(inventory?.netProfit)}
              icon={<DollarSign size={20} />}
              color="blue"
              changeLabel={t('finance.accrualBasisLabel', { basis: inventory?.accountingBasis || t('finance.actualBasis') })}
            />
            <StatCard
              title={t('finance.netVatLiability')}
              value={etb(tax?.netVatPayableOrCredit)}
              icon={<ReceiptText size={20} />}
              color="amber"
              changeLabel={t('finance.outputLabel', { amount: etb(tax?.outputVat) })}
            />
            <StatCard
              title={t('finance.totalEmployerPayrollCost')}
              value={etb(payroll?.totalEmployerPayrollCost)}
              icon={<Users size={20} />}
              color="purple"
              changeLabel={payroll?.hasPayrollData ? t('finance.grossLabel', { amount: etb(payroll?.grossPayroll) }) : t('finance.noPayrollDataRecorded')}
            />
          </div>

          {/* DEDICATED SECTION: Accounting Intelligence & General Ledger */}
          <div className="rounded-2xl border border-gray-200 bg-white p-6 shadow-sm dark:border-gray-700 dark:bg-gray-800">
            <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 border-b border-gray-100 pb-4 dark:border-gray-700">
              <div>
                <h2 className="text-lg font-bold text-gray-900 dark:text-white flex items-center gap-2">
                  <BookOpen className="w-5 h-5 text-indigo-600" />
                  {t('finance.doubleEntryTitle')}
                </h2>
                <p className="text-xs text-gray-500 mt-0.5">
                  {t('finance.doubleEntrySubtitle')}
                </p>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <Link
                  href="/accountant"
                  className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-indigo-700 shadow-xs"
                >
                  <BookOpen className="w-3.5 h-3.5" />
                  {t('finance.accountantWorkspace')}
                </Link>
                <Link
                  href="/accountant/trial-balance"
                  className="inline-flex items-center gap-1 text-xs font-semibold text-gray-700 dark:text-gray-300 hover:text-indigo-600 bg-gray-50 dark:bg-gray-700 px-3 py-1.5 rounded-lg border border-gray-200 dark:border-gray-600"
                >
                  {t('finance.trialBalanceLink')} {t('finance.rarr')} </Link>
              </div>
            </div>

            <div className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
              <div className="rounded-xl border border-gray-100 bg-gray-50 p-4 dark:border-gray-700 dark:bg-gray-900/50">
                <span className="text-xs font-medium text-gray-500">{t('finance.trialBalanceStatus')}</span>
                <div className="mt-1 flex items-center gap-2">
                  {tbQuery.data?.balanced ? (
                    <span className="flex items-center gap-1 text-sm font-bold text-emerald-600 dark:text-emerald-400">
                      <ShieldCheck className="w-4 h-4" /> {t('finance.strictEquilibrium')}
                    </span>
                  ) : (
                    <span className="flex items-center gap-1 text-sm font-bold text-amber-600 dark:text-amber-400">
                      <Clock className="w-4 h-4" /> {t('finance.pendingValidation')}
                    </span>
                  )}
                </div>
                <p className="mt-1 text-xs text-gray-500">
                  {t('finance.totalDebitsEquals', { amount: etb(tbQuery.data?.totalDebit) })}
                </p>
              </div>

              <div className="rounded-xl border border-gray-100 bg-gray-50 p-4 dark:border-gray-700 dark:bg-gray-900/50">
                <span className="text-xs font-medium text-gray-500">{t('finance.subledgerReconciliation')}</span>
                <div className="mt-1 flex items-center gap-2">
                  <span className={`text-sm font-bold ${(reconQuery.data?.discrepanciesCount ?? 0) === 0 ? 'text-emerald-600 dark:text-emerald-400' : 'text-red-600 dark:text-red-400'}`}>
                    {(reconQuery.data?.discrepanciesCount ?? 0) === 0
                      ? t('finance.fullyReconciled')
                      : t('finance.discrepanciesCount', { count: formatNumber(reconQuery.data?.discrepanciesCount ?? 0) })}
                  </span>
                </div>
                <p className="mt-1 text-xs text-gray-500">
                  {t('finance.itemsVerifiedAgainstGl', { count: formatNumber(reconQuery.data?.totalChecked ?? 0) })}
                </p>
              </div>

              <div className="rounded-xl border border-gray-100 bg-gray-50 p-4 dark:border-gray-700 dark:bg-gray-900/50">
                <span className="text-xs font-medium text-gray-500">{t('finance.standardChartOfAccounts')}</span>
                <p className="mt-1 text-sm font-bold text-gray-900 dark:text-gray-100">
                  {t('finance.activeAccountsCount', { count: formatNumber(tbQuery.data?.items?.length ?? 0) })}
                </p>
                <Link href="/accountant/chart-of-accounts" className="mt-1 block text-xs text-indigo-600 hover:underline dark:text-indigo-400">
                  {t('finance.viewChartOfAccounts')} {t('finance.rarr')} </Link>
              </div>

              <div className="rounded-xl border border-gray-100 bg-gray-50 p-4 dark:border-gray-700 dark:bg-gray-900/50">
                <span className="text-xs font-medium text-gray-500">{t('finance.financialStatements')}</span>
                <div className="mt-2 flex flex-wrap gap-2 text-xs">
                  <Link href="/accountant/profit-loss" className="font-semibold text-blue-600 hover:underline dark:text-blue-400">
                    {t('finance.pnlShort')}
                  </Link>
                  <span className="text-gray-300 dark:text-gray-600">|</span>
                  <Link href="/accountant/balance-sheet" className="font-semibold text-blue-600 hover:underline dark:text-blue-400">
                    {t('finance.balanceSheet')}
                  </Link>
                  <span className="text-gray-300 dark:text-gray-600">|</span>
                  <Link href="/accountant/journal" className="font-semibold text-blue-600 hover:underline dark:text-blue-400">
                    {t('finance.journals')}
                  </Link>
                  <span className="text-gray-300 dark:text-gray-600">|</span>
                  <Link href="/accountant/ledger" className="font-semibold text-blue-600 hover:underline dark:text-blue-400">
                    {t('finance.ledger')}
                  </Link>
                </div>
              </div>
            </div>
          </div>

          {/* DEDICATED SECTION: Tax & Payroll Intelligence */}
          <div className="space-y-6">
            <div className="border-b pb-3 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2">
              <div>
                <h2 className="text-xl font-bold tracking-tight text-gray-900 dark:text-white flex items-center gap-2">
                  <Scale className="w-6 h-6 text-blue-600" />
                  {t('finance.taxPayrollIntelligence')}
                </h2>
                <p className="text-xs text-gray-500 mt-0.5">
                  {t('finance.taxPayrollSubtitle')}
                </p>
              </div>
              <div className="flex items-center gap-2">
                <Link
                  href="/tax"
                  className="inline-flex items-center gap-1 text-xs font-semibold text-blue-600 hover:text-blue-700 bg-blue-50 dark:bg-blue-900/30 px-2.5 py-1.5 rounded-md border border-blue-200 dark:border-blue-800"
                >
                  {t('finance.taxDashboard')} <ExternalLink className="w-3.5 h-3.5" />
                </Link>
                <Link
                  href="/payroll"
                  className="inline-flex items-center gap-1 text-xs font-semibold text-purple-600 hover:text-purple-700 bg-purple-50 dark:bg-purple-900/30 px-2.5 py-1.5 rounded-md border border-purple-200 dark:border-purple-800"
                >
                  {t('finance.payrollDashboard')} <ExternalLink className="w-3.5 h-3.5" />
                </Link>
              </div>
            </div>

            {/* 3 Summary Cards */}
            <div className="grid gap-6 lg:grid-cols-3">
              {/* Card 1: Tax Summary */}
              <Card className="border-t-4 border-t-amber-500 shadow-sm">
                <CardHeader className="pb-3 border-b">
                  <div className="flex items-center justify-between">
                    <h3 className="font-semibold text-gray-900 dark:text-white flex items-center gap-2">
                      <ReceiptText className="w-4 h-4 text-amber-600" />
                      {t('finance.taxSummary')}
                    </h3>
                    <Link href="/tax" className="text-xs text-amber-600 hover:underline">
                      {t('finance.drillDown')} {t('finance.rarr')} </Link>
                  </div>
                </CardHeader>
                <CardContent className="pt-4 space-y-3 text-sm">
                  <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800">
                    <span className="text-gray-500">{t('finance.taxableSales')}</span>
                    <span className="font-semibold text-gray-900 dark:text-white">{etb(tax?.taxableSales)}</span>
                  </div>
                  <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800">
                    <span className="text-gray-500">{t('finance.outputVat15')}</span>
                    <span className="font-semibold text-blue-600">{etb(tax?.outputVat)}</span>
                  </div>
                  <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800">
                    <span className="text-gray-500">{t('finance.recoverableInputVat')}</span>
                    <span className="font-semibold text-emerald-600">-{etb(tax?.recoverableInputVat)}</span>
                  </div>
                  <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800 bg-amber-50/50 dark:bg-amber-950/20 px-2 rounded">
                    <span className="font-medium text-amber-900 dark:text-amber-200">{t('finance.netVatPayable')}</span>
                    <span className="font-bold text-amber-700 dark:text-amber-400">{etb(tax?.netVatPayableOrCredit)}</span>
                  </div>
                  <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800">
                    <span className="text-gray-500">{t('finance.taxPaymentsRecorded')}</span>
                    <span className="font-semibold text-emerald-700">{etb(tax?.taxPaymentsMade)}</span>
                  </div>
                  <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800">
                    <span className="text-gray-500">{t('finance.outstandingTaxLiabilities')}</span>
                    <span className="font-semibold text-red-600">{etb(tax?.outstandingTaxLiabilities)}</span>
                  </div>
                  <div className="flex justify-between items-center py-1">
                    <span className="text-gray-500">{t('finance.estimatedIncomeTax')}</span>
                    <span className="font-medium text-gray-700 dark:text-gray-300">{etb(tax?.estimatedIncomeTax)}</span>
                  </div>
                </CardContent>
              </Card>

              {/* Card 2: Payroll Summary */}
              <Card className="border-t-4 border-t-purple-500 shadow-sm">
                <CardHeader className="pb-3 border-b">
                  <div className="flex items-center justify-between">
                    <h3 className="font-semibold text-gray-900 dark:text-white flex items-center gap-2">
                      <Users className="w-4 h-4 text-purple-600" />
                      {t('finance.payrollSummary')}
                    </h3>
                    <Link href="/payroll" className="text-xs text-purple-600 hover:underline">
                      {t('finance.drillDown')} {t('finance.rarr')} </Link>
                  </div>
                </CardHeader>
                <CardContent className="pt-4 space-y-3 text-sm">
                  {!payroll?.hasPayrollData ? (
                    <div className="py-8 text-center">
                      <Users className="w-8 h-8 text-gray-300 mx-auto mb-2" />
                      <p className="text-xs text-gray-500">{t('finance.noPayrollRecordsYet')}</p>
                      <Link
                        href="/payroll"
                        className="mt-3 inline-block text-xs text-purple-600 font-semibold hover:underline"
                      >
                        {t('finance.configureProfilesGeneratePeriod')} {t('finance.rarr')} </Link>
                    </div>
                  ) : (
                    <>
                      <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800">
                        <span className="text-gray-500">{t('finance.grossPayroll')}</span>
                        <span className="font-semibold text-gray-900 dark:text-white">{etb(payroll.grossPayroll)}</span>
                      </div>
                      <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800">
                        <span className="text-gray-500">{t('finance.employmentTaxWithheld')}</span>
                        <span className="font-medium text-amber-600">-{etb(payroll.employmentTaxWithheld)}</span>
                      </div>
                      <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800">
                        <span className="text-gray-500">{t('finance.employeePension7')}</span>
                        <span className="font-medium text-blue-600">-{etb(payroll.employeePension)}</span>
                      </div>
                      <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800">
                        <span className="text-gray-500">{t('finance.totalDeductions')}</span>
                        <span className="font-medium text-red-500">-{etb(payroll.totalDeductions)}</span>
                      </div>
                      <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800 bg-purple-50/50 dark:bg-purple-950/20 px-2 rounded">
                        <span className="font-medium text-purple-900 dark:text-purple-200">{t('finance.netPayrollPayable')}</span>
                        <span className="font-bold text-purple-700 dark:text-purple-400">{etb(payroll.netPayrollPayable)}</span>
                      </div>
                      <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800">
                        <span className="text-gray-500">{t('finance.employerPension11')}</span>
                        <span className="font-medium text-indigo-600">+{etb(payroll.employerPension)}</span>
                      </div>
                      <div className="flex justify-between items-center py-1">
                        <span className="text-gray-500 font-medium">{t('finance.totalEmployerCost')}</span>
                        <span className="font-bold text-gray-900 dark:text-white">{etb(payroll.totalEmployerPayrollCost)}</span>
                      </div>
                    </>
                  )}
                </CardContent>
              </Card>

              {/* Card 3: Inventory & Business Summary */}
              <Card className="border-t-4 border-t-emerald-500 shadow-sm">
                <CardHeader className="pb-3 border-b">
                  <div className="flex items-center justify-between">
                    <h3 className="font-semibold text-gray-900 dark:text-white flex items-center gap-2">
                      <Package className="w-4 h-4 text-emerald-600" />
                      {t('finance.inventoryBusinessSummary')}
                    </h3>
                    <span className="text-xs text-gray-500">{t('finance.ledgerMetrics')}</span>
                  </div>
                </CardHeader>
                <CardContent className="pt-4 space-y-3 text-sm">
                  <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800">
                    <span className="text-gray-500">{t('finance.inventoryValuation')}</span>
                    <span className="font-semibold text-emerald-600">{etb(inventory?.inventoryValuation)}</span>
                  </div>
                  <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800">
                    <span className="text-gray-500">{t('finance.costOfGoodsSoldCogs')}</span>
                    <span className="font-semibold text-gray-700 dark:text-gray-300">{etb(inventory?.costOfGoodsSold)}</span>
                  </div>
                  <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800">
                    <span className="text-gray-500">{t('finance.netSales')}</span>
                    <span className="font-semibold text-gray-900 dark:text-white">{etb(inventory?.netSales)}</span>
                  </div>
                  <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800">
                    <span className="text-gray-500">{t('finance.salesReturns')}</span>
                    <span className="font-medium text-red-500">-{etb(inventory?.salesReturns)}</span>
                  </div>
                  <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800">
                    <span className="text-gray-500">{t('finance.purchaseTotals')}</span>
                    <span className="font-medium text-gray-700 dark:text-gray-300">{etb(inventory?.purchaseTotals)}</span>
                  </div>
                  <div className="flex justify-between items-center py-1 border-b border-gray-100 dark:border-gray-800">
                    <span className="text-gray-500">{t('finance.recordedOperatingExpenses')}</span>
                    <span className="font-medium text-gray-700 dark:text-gray-300">{etb(inventory?.recordedExpenses)}</span>
                  </div>
                  <div className="flex justify-between items-center py-1 bg-emerald-50/50 dark:bg-emerald-950/20 px-2 rounded">
                    <span className="font-bold text-emerald-900 dark:text-emerald-200">{t('finance.netProfit')}</span>
                    <span className="font-bold text-emerald-700 dark:text-emerald-400">{etb(inventory?.netProfit)}</span>
                  </div>
                </CardContent>
              </Card>
            </div>

            {/* 8 NUMERICAL RECHARTS VISUALIZATIONS */}
            <div className="pt-4">
              <h3 className="text-lg font-bold tracking-tight text-gray-900 dark:text-white mb-4 flex items-center gap-2">
                <Layers className="w-5 h-5 text-indigo-600" />
                {t('finance.financialAnalyticsTitle')}
              </h3>

              <div className="grid gap-6 md:grid-cols-2">
                {/* Chart 1: Monthly Output VAT vs Recoverable Input VAT */}
                <Card className="shadow-xs">
                  <CardHeader className="pb-2">
                    <h4 className="text-sm font-semibold text-gray-900 dark:text-white">
                      {t('finance.chartMonthlyVatTitle')}
                    </h4>
                    <p className="text-xs text-gray-500">{t('finance.chartMonthlyVatSubtitle')}</p>
                  </CardHeader>
                  <CardContent className="h-64 pt-2">
                    <ResponsiveContainer width="100%" height="100%">
                      <BarChart data={(charts?.monthlyVat || []).map((point, index) => ({ ...point, chartKey: `${point.month}-${index}` }))}>
                        <CartesianGrid strokeDasharray="3 3" opacity={0.3} />
                        <XAxis dataKey="month" fontSize={11} />
                        <YAxis tickFormatter={etbCompact} fontSize={11} />
                        <Tooltip formatter={(val: any) => [etb(Number(val)), '']} />
                        <Legend wrapperStyle={{ fontSize: '12px' }} />
                        <Bar dataKey="outputVat" name={t('finance.outputVat15')} fill="#3b82f6" radius={[4, 4, 0, 0]} />
                        <Bar dataKey="inputVat" name={t('finance.recoverableInputVat')} fill="#10b981" radius={[4, 4, 0, 0]} />
                      </BarChart>
                    </ResponsiveContainer>
                  </CardContent>
                </Card>

                {/* Chart 2: Tax Liabilities vs Recorded Tax Payments */}
                <Card className="shadow-xs">
                  <CardHeader className="pb-2">
                    <h4 className="text-sm font-semibold text-gray-900 dark:text-white">
                      {t('finance.chartTaxLiabilitiesTitle')}
                    </h4>
                    <p className="text-xs text-gray-500">{t('finance.chartTaxLiabilitiesSubtitle')}</p>
                  </CardHeader>
                  <CardContent className="h-64 pt-2">
                    <ResponsiveContainer width="100%" height="100%">
                      <BarChart data={(charts?.taxLiabilitiesVsPayments || []).map((point, index) => ({ ...point, chartKey: `${point.month}-${index}` }))}>
                        <CartesianGrid strokeDasharray="3 3" opacity={0.3} />
                        <XAxis dataKey="month" fontSize={11} />
                        <YAxis tickFormatter={etbCompact} fontSize={11} />
                        <Tooltip formatter={(val: any) => [etb(Number(val)), '']} />
                        <Legend wrapperStyle={{ fontSize: '12px' }} />
                        <Bar dataKey="liability" name={t('finance.taxLiability')} fill="#ef4444" radius={[4, 4, 0, 0]} />
                        <Bar dataKey="payment" name={t('finance.taxPayments')} fill="#059669" radius={[4, 4, 0, 0]} />
                      </BarChart>
                    </ResponsiveContainer>
                  </CardContent>
                </Card>

                {/* Chart 3: Gross Payroll vs Net Payroll Over Time */}
                <Card className="shadow-xs">
                  <CardHeader className="pb-2">
                    <h4 className="text-sm font-semibold text-gray-900 dark:text-white">
                      {t('finance.chartPayrollGrossVsNetTitle')}
                    </h4>
                    <p className="text-xs text-gray-500">{t('finance.chartPayrollGrossVsNetSubtitle')}</p>
                  </CardHeader>
                  <CardContent className="h-64 pt-2">
                    <ResponsiveContainer width="100%" height="100%">
                      <BarChart data={(charts?.payrollGrossVsNet || []).map((point, index) => ({ ...point, chartKey: `${point.month}-${index}` }))}>
                        <CartesianGrid strokeDasharray="3 3" opacity={0.3} />
                        <XAxis dataKey="month" fontSize={11} />
                        <YAxis tickFormatter={etbCompact} fontSize={11} />
                        <Tooltip formatter={(val: any) => [etb(Number(val)), '']} />
                        <Legend wrapperStyle={{ fontSize: '12px' }} />
                        <Bar dataKey="grossPayroll" name={t('finance.grossPayroll')} fill="#8b5cf6" radius={[4, 4, 0, 0]} />
                        <Bar dataKey="netPayroll" name={t('finance.netPayroll')} fill="#06b6d4" radius={[4, 4, 0, 0]} />
                        <Bar dataKey="deductions" name={t('finance.totalDeductions')} fill="#f59e0b" radius={[4, 4, 0, 0]} />
                      </BarChart>
                    </ResponsiveContainer>
                  </CardContent>
                </Card>

                {/* Chart 4: Employee Income Tax and Pension Contribution Trends */}
                <Card className="shadow-xs">
                  <CardHeader className="pb-2">
                    <h4 className="text-sm font-semibold text-gray-900 dark:text-white">
                      {t('finance.chartEmployeeTaxPensionTitle')}
                    </h4>
                    <p className="text-xs text-gray-500">{t('finance.chartEmployeeTaxPensionSubtitle')}</p>
                  </CardHeader>
                  <CardContent className="h-64 pt-2">
                    <ResponsiveContainer width="100%" height="100%">
                      <LineChart data={(charts?.employeeTaxPensionTrends || []).map((point, index) => ({ ...point, chartKey: `${point.month}-${index}` }))}>
                        <CartesianGrid strokeDasharray="3 3" opacity={0.3} />
                        <XAxis dataKey="month" fontSize={11} />
                        <YAxis tickFormatter={etbCompact} fontSize={11} />
                        <Tooltip formatter={(val: any) => [etb(Number(val)), '']} />
                        <Legend wrapperStyle={{ fontSize: '12px' }} />
                        <Line type="monotone" dataKey="incomeTax" name={t('finance.incomeTax')} stroke="#f59e0b" strokeWidth={2} dot={{ r: 3 }} />
                        <Line type="monotone" dataKey="employeePension" name={t('finance.empPension7')} stroke="#3b82f6" strokeWidth={2} dot={{ r: 3 }} />
                        <Line type="monotone" dataKey="employerPension" name={t('finance.coPension11')} stroke="#8b5cf6" strokeWidth={2} dot={{ r: 3 }} />
                      </LineChart>
                    </ResponsiveContainer>
                  </CardContent>
                </Card>

                {/* Chart 5: Employer Payroll Costs Over Time */}
                <Card className="shadow-xs">
                  <CardHeader className="pb-2">
                    <h4 className="text-sm font-semibold text-gray-900 dark:text-white">
                      {t('finance.chartEmployerCostTitle')}
                    </h4>
                    <p className="text-xs text-gray-500">{t('finance.chartEmployerCostSubtitle')}</p>
                  </CardHeader>
                  <CardContent className="h-64 pt-2">
                    <ResponsiveContainer width="100%" height="100%">
                      <AreaChart data={(charts?.employerCostTrends || []).map((point, index) => ({ ...point, chartKey: `${point.month}-${index}` }))}>
                        <CartesianGrid strokeDasharray="3 3" opacity={0.3} />
                        <XAxis dataKey="month" fontSize={11} />
                        <YAxis tickFormatter={etbCompact} fontSize={11} />
                        <Tooltip formatter={(val: any) => [etb(Number(val)), '']} />
                        <Legend wrapperStyle={{ fontSize: '12px' }} />
                        <Area type="monotone" dataKey="totalEmployerCost" name={t('finance.totalEmployerCost')} stroke="#4f46e5" fill="#e0e7ff" fillOpacity={0.6} />
                        <Area type="monotone" dataKey="grossSalary" name={t('finance.grossSalary')} stroke="#8b5cf6" fill="#ede9fe" fillOpacity={0.6} />
                      </AreaChart>
                    </ResponsiveContainer>
                  </CardContent>
                </Card>

                {/* Chart 6: Monthly Sales, Cost of Goods Sold, and Gross Profit */}
                <Card className="shadow-xs">
                  <CardHeader className="pb-2">
                    <h4 className="text-sm font-semibold text-gray-900 dark:text-white">
                      {t('finance.chartSalesCogsProfitTitle')}
                    </h4>
                    <p className="text-xs text-gray-500">{t('finance.chartSalesCogsProfitSubtitle')}</p>
                  </CardHeader>
                  <CardContent className="h-64 pt-2">
                    <ResponsiveContainer width="100%" height="100%">
                      <BarChart data={(charts?.salesCogsProfitTrends || []).map((point, index) => ({ ...point, chartKey: `${point.month}-${index}` }))}>
                        <CartesianGrid strokeDasharray="3 3" opacity={0.3} />
                        <XAxis dataKey="month" fontSize={11} />
                        <YAxis tickFormatter={etbCompact} fontSize={11} />
                        <Tooltip formatter={(val: any) => [etb(Number(val)), '']} />
                        <Legend wrapperStyle={{ fontSize: '12px' }} />
                        <Bar dataKey="sales" name={t('finance.sales')} fill="#10b981" radius={[4, 4, 0, 0]} />
                        <Bar dataKey="cogs" name={t('finance.cogsShort')} fill="#f43f5e" radius={[4, 4, 0, 0]} />
                        <Bar dataKey="grossProfit" name={t('finance.grossProfit')} fill="#3b82f6" radius={[4, 4, 0, 0]} />
                      </BarChart>
                    </ResponsiveContainer>
                  </CardContent>
                </Card>

                {/* Chart 7: Tax and Payroll Liabilities by Status */}
                <Card className="shadow-xs">
                  <CardHeader className="pb-2">
                    <h4 className="text-sm font-semibold text-gray-900 dark:text-white">
                      {t('finance.chartLiabilitiesByStatusTitle')}
                    </h4>
                    <p className="text-xs text-gray-500">{t('finance.chartLiabilitiesByStatusSubtitle')}</p>
                  </CardHeader>
                  <CardContent className="h-64 pt-2">
                    <ResponsiveContainer width="100%" height="100%">
                      <BarChart data={charts?.liabilitiesByStatus || []} layout="vertical">
                        <CartesianGrid strokeDasharray="3 3" opacity={0.3} />
                        <XAxis type="number" tickFormatter={etbCompact} fontSize={11} />
                        <YAxis type="category" dataKey="category" fontSize={11} width={80} />
                        <Tooltip formatter={(val: any) => [etb(Number(val)), '']} />
                        <Legend wrapperStyle={{ fontSize: '12px' }} />
                        <Bar dataKey="paid" name={t('common.paid')} fill="#10b981" stackId="a" />
                        <Bar dataKey="approved" name={t('common.approved')} fill="#3b82f6" stackId="a" />
                        <Bar dataKey="draft" name={t('common.draft')} fill="#9ca3af" stackId="a" />
                        <Bar dataKey="outstanding" name={t('finance.outstanding')} fill="#ef4444" stackId="a" />
                      </BarChart>
                    </ResponsiveContainer>
                  </CardContent>
                </Card>

                {/* Chart 8: Inventory Value vs. Sales and Cost of Goods Sold */}
                <Card className="shadow-xs">
                  <CardHeader className="pb-2">
                    <h4 className="text-sm font-semibold text-gray-900 dark:text-white">
                      {t('finance.chartInventoryVsSalesTitle')}
                    </h4>
                    <p className="text-xs text-gray-500">{t('finance.chartInventoryVsSalesSubtitle')}</p>
                  </CardHeader>
                  <CardContent className="h-64 pt-2">
                    <ResponsiveContainer width="100%" height="100%">
                      <LineChart data={(charts?.inventoryVsSales || []).map((point, index) => ({ ...point, chartKey: `${point.month}-${index}` }))}>
                        <CartesianGrid strokeDasharray="3 3" opacity={0.3} />
                        <XAxis dataKey="month" fontSize={11} />
                        <YAxis tickFormatter={etbCompact} fontSize={11} />
                        <Tooltip formatter={(val: any) => [etb(Number(val)), '']} />
                        <Legend wrapperStyle={{ fontSize: '12px' }} />
                        <Line type="monotone" dataKey="inventoryValue" name={t('finance.inventoryValue')} stroke="#10b981" strokeWidth={2} dot={{ r: 3 }} />
                        <Line type="monotone" dataKey="sales" name={t('finance.sales')} stroke="#3b82f6" strokeWidth={2} dot={{ r: 3 }} />
                        <Line type="monotone" dataKey="cogs" name={t('finance.cogsShort')} stroke="#f43f5e" strokeWidth={2} dot={{ r: 3 }} />
                      </LineChart>
                    </ResponsiveContainer>
                  </CardContent>
                </Card>
              </div>
            </div>
          </div>

          {/* Interactive Utility: Receipt Tax Calculator (Preserved) */}
          <Card className="border shadow-xs">
            <CardHeader>
              <h3 className="font-semibold text-gray-900 dark:text-white flex items-center gap-2">
                <FileUp className="w-5 h-5 text-gray-600" />
                {t('finance.receiptTaxCalculatorTitle')}
              </h3>
              <p className="text-xs text-gray-500">
                {t('finance.receiptTaxCalculatorSubtitle')}
              </p>
            </CardHeader>
            <CardContent>
              <form
                className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4 items-end"
                onSubmit={(e) => {
                  e.preventDefault();
                  calculate.mutate({
                    amount: Number(amount),
                    treatment,
                    taxInclusive: inclusive,
                    receiptName: receipt?.name,
                  });
                }}
              >
                <div>
                  <label className="block text-xs font-medium text-gray-700 dark:text-gray-300 mb-1">
                    {t('finance.receiptAttachmentLocal')}
                  </label>
                  <input
                    className="block w-full text-xs text-gray-500 border rounded-lg p-2"
                    type="file"
                    accept="image/*,.pdf"
                    onChange={choose}
                  />
                </div>
                <div>
                  <Input
                    required
                    label={t('finance.receiptAmountEtb')}
                    type="number"
                    min="0"
                    step="0.01"
                    value={amount}
                    onChange={(e) => setAmount(e.target.value)}
                  />
                </div>
                <div>
                  <Select
                    label={t('finance.taxTreatment')}
                    options={[
                      { value: 'STANDARD', label: t('finance.standardRated15') },
                      { value: 'ZERO_RATED', label: t('finance.zeroRated0') },
                      { value: 'EXEMPT', label: t('finance.exemptSupply') },
                    ]}
                    value={treatment}
                    onChange={(e) => setTreatment(e.target.value)}
                  />
                </div>
                <div className="flex items-center gap-3">
                  <label className="flex items-center gap-2 text-xs text-gray-700 dark:text-gray-300">
                    <input
                      type="checkbox"
                      checked={inclusive}
                      onChange={(e) => setInclusive(e.target.checked)}
                      className="rounded text-blue-600"
                    />
                    {t('finance.vatInclusive')}
                  </label>
                  <Button type="submit" loading={calculate.isPending} size="sm">
                    {t('finance.calculate')}
                  </Button>
                </div>
              </form>

              {calculate.data && (
                <div className="mt-4 rounded-lg bg-blue-50 p-4 text-xs dark:bg-blue-900/20 border border-blue-200">
                  <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
                    <div>
                      <span className="text-gray-500 block">{t('finance.taxableBase')}</span>
                      <b className="text-sm font-semibold">{etb(calculate.data.taxableAmount)}</b>
                    </div>
                    <div>
                      <span className="text-gray-500 block">{t('finance.vat15')}</span>
                      <b className="text-sm font-semibold text-blue-600">{etb(calculate.data.taxAmount)}</b>
                    </div>
                    <div>
                      <span className="text-gray-500 block">{t('finance.totalAmount')}</span>
                      <b className="text-sm font-semibold text-gray-900 dark:text-white">
                        {etb(calculate.data.totalAmount)}
                      </b>
                    </div>
                    <div>
                      <span className="text-gray-500 block">{t('finance.notice')}</span>
                      <span className="text-amber-700 dark:text-amber-400 font-medium">
                        {calculate.data.notice}
                      </span>
                    </div>
                  </div>
                </div>
              )}
            </CardContent>
          </Card>
        </>
      )}
    </div>
  );
}
