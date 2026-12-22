'use client';
import React, { useMemo, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  ArrowRight,
  Banknote,
  Calendar,
  CheckCircle2,
  Clock,
  CreditCard,
  DollarSign,
  HelpCircle,
  Info,
  Loader2,
  Package,
  Receipt,
  RefreshCw,
  ShoppingCart,
  Sparkles,
  Store,
  TrendingDown,
  TrendingUp,
  User,
  XCircle,
} from 'lucide-react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Line,
  LineChart,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { Card, CardContent, CardHeader } from '@/components/ui/Card';
import Badge from '@/components/ui/Badge';
import Button from '@/components/ui/Button';
import StatCard from '@/components/ui/StatCard';
import { StatCardSkeleton } from '@/components/ui/Skeleton';
import SalesOrderTable from '@/components/dashboard/SalesOrderTable';
import { useSalesSummary, useOperationalForecast } from '@/hooks/useAiDashboard';
import { useAuth } from '@/lib/auth/AuthProvider';
import { useLocale } from '@/i18n';
import type { SalesSummary, OperationalSalesForecast } from '@/lib/api/aiApi';

const PAYMENT_COLORS = ['#3b82f6', '#10b981', '#f59e0b', '#8b5cf6', '#ec4899', '#6366f1'];

export default function CashierDashboard() {
  const { user } = useAuth();
  const { t, formatCurrency, formatDate, formatNumber } = useLocale();
  const todayStr = useMemo(() => new Date().toISOString().slice(0, 10), []);
  const todayRange = useMemo(() => ({ from: todayStr, to: todayStr }), [todayStr]);

  // Scoped to current cashier's own orders today
  const salesSummaryQuery = useSalesSummary(todayRange);
  const operationalForecastQuery = useOperationalForecast();

  const summary = salesSummaryQuery.data;
  const forecast = operationalForecastQuery.data;
  const isRefreshing = salesSummaryQuery.isFetching || operationalForecastQuery.isFetching;

  const handleRefresh = () => {
    salesSummaryQuery.refetch();
    operationalForecastQuery.refetch();
  };

  // Prepare hourly data combining actual observed sales and forecast distribution
  const hourlyData = useMemo(() => {
    if (!summary?.hourlySales) return [];
    const points = [];
    const currentHour = new Date().getHours();

    for (let h = 7; h <= 21; h++) {
      const hStr = String(h);
      const actualSales = summary.hourlySales[hStr] ?? 0;

      points.push({
        hour: `${h.toString().padStart(2, '0')}:00`,
        hourNum: h,
        actualSales: h <= currentHour ? actualSales : null,
        // The API sends peak hours, not a per-hour historical average. The
        // previous code looked for `hourlyDistribution`, which no endpoint
        // returns, so every value defaulted to 0 and the "Historical Average"
        // bar rendered as a flat line at zero: a chart of nothing, labelled as
        // though it were history. Peak hours are the real signal available.
        isPeak: (forecast?.peakHours ?? []).includes(h),
        isCurrent: h === currentHour,
      });
    }
    return points;
  }, [summary?.hourlySales, forecast?.peakHours]);

  // Prepare payment method distribution data
  const paymentData = useMemo(() => {
    if (!summary?.paymentMethods) return [];
    return Object.entries(summary.paymentMethods)
      .filter(([_, amount]) => amount > 0)
      .map(([method, amount], idx) => ({
        name: method,
        value: amount,
        color: PAYMENT_COLORS[idx % PAYMENT_COLORS.length],
      }));
  }, [summary?.paymentMethods]);

  return (
    <div className="space-y-6">
      {/* ── Cashier Header & Identity Banner ────────────────────────────── */}
      <div className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-blue-100 bg-gradient-to-r from-blue-50/70 via-indigo-50/50 to-white dark:border-blue-900/30 dark:from-blue-950/20 dark:via-gray-900 dark:to-gray-900 p-4 sm:p-5">
        <div className="flex items-center gap-3 sm:gap-4">
          <div className="rounded-xl bg-blue-600 p-3 text-white shadow-sm">
            <Store size={24} />
          </div>
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-xl sm:text-2xl font-bold text-gray-900 dark:text-gray-100">
                {t('dashboard.cashierStation', { name: user?.fullName || t('dashboard.shiftActive') })}
              </h1>
              <Badge variant="info">
                {summary?.scope === 'ALL_SALES' ? t('dashboard.branchScope') : t('dashboard.personalScope')}
              </Badge>
              {summary?.branch && (
                <span className="text-xs font-medium text-gray-500 dark:text-gray-500">
                  {t('dashboard.branchLabel', { branch: summary.branch })}
                </span>
              )}
            </div>
            <p className="mt-0.5 text-xs text-gray-500 dark:text-gray-500">
              {t('dashboard.cashierSubtitle', { date: formatDate(todayStr) })}
            </p>
          </div>
        </div>

        <div className="flex items-center gap-2">
          <Button
            variant="outline"
            size="sm"
            onClick={handleRefresh}
            disabled={isRefreshing}
            className="flex items-center gap-1.5"
          >
            <RefreshCw size={14} className={isRefreshing ? 'animate-spin' : ''} />
            <span>{isRefreshing ? t('dashboard.refreshing') : t('dashboard.refreshShift')}</span>
          </Button>
        </div>
      </div>

      {/* ── Error Banner if any ─────────────────────────────────────────── */}
      {salesSummaryQuery.error && (
        <div className="rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-800 dark:border-red-900/40 dark:bg-red-950/20 dark:text-red-300">
          <div className="flex items-center gap-2 font-medium">
            <AlertCircle size={16} />
            {t('dashboard.shiftSummaryErrorTitle')}
          </div>
          <p className="mt-1 text-xs">
            {salesSummaryQuery.error instanceof Error
              ? salesSummaryQuery.error.message
              : t('dashboard.shiftSummaryErrorFallback')}
          </p>
        </div>
      )}

      {/* ── Today's Exact Sales Summary Cards ───────────────────────────── */}
      <div>
        <h2 className="text-sm font-semibold uppercase tracking-wider text-gray-500 dark:text-gray-500 mb-3 flex items-center gap-2">
          <Receipt size={16} className="text-blue-500" />
          {t('dashboard.todaysShiftMetrics')}
        </h2>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {salesSummaryQuery.isLoading || !summary ? (
            Array.from({ length: 8 }).map((_, i) => <StatCardSkeleton key={i} />)
          ) : (
            <>
              {/* Card 1: Completed Sales & Orders Created */}
              <StatCard
                title={t('dashboard.completedSales')}
                value={formatNumber(summary.completedSales)}
                changeLabel={t('dashboard.ordersCreatedToday', { count: formatNumber(summary.ordersCreated) })}
                icon={<CheckCircle2 size={22} />}
                color="blue"
              />

              {/* Card 2: Gross Sales */}
              <StatCard
                title={t('dashboard.grossSales')}
                value={formatCurrency(summary.grossSales)}
                changeLabel={t('dashboard.excludesDeductions')}
                icon={<DollarSign size={22} />}
                color="emerald"
              />

              {/* Card 3: Net Sales */}
              <StatCard
                title={t('dashboard.netSales')}
                value={formatCurrency(summary.netSales)}
                changeLabel={t('dashboard.netSalesFormula', {
                  discounts: formatCurrency(summary.discounts),
                  returns: formatCurrency(summary.returns),
                })}
                icon={<TrendingUp size={22} />}
                color="purple"
              />

              {/* Card 4: Amount Collected */}
              <StatCard
                title={t('dashboard.amountCollected')}
                value={formatCurrency(summary.amountCollected)}
                changeLabel={
                  summary.outstanding > 0
                    ? t('dashboard.outstandingCredit', { amount: formatCurrency(summary.outstanding) })
                    : t('dashboard.fullySettled')
                }
                icon={<Banknote size={22} />}
                color={summary.outstanding > 0 ? 'amber' : 'emerald'}
              />

              {/* Card 5: Average Order Value */}
              <StatCard
                title={t('dashboard.averageOrderValue')}
                value={formatCurrency(summary.averageOrderValue)}
                changeLabel={t('dashboard.totalUnitsRungUp', { count: formatNumber(summary.unitsSold) })}
                icon={<ShoppingCart size={22} />}
                color="blue"
              />

              {/* Card 6: Discounts & Tax */}
              <StatCard
                title={t('dashboard.discountsGiven')}
                value={formatCurrency(summary.discounts)}
                changeLabel={
                  summary.tax
                    ? t('dashboard.taxesCollected', { amount: formatCurrency(summary.tax) })
                    : t('dashboard.reportedSeparately')
                }
                icon={<CreditCard size={22} />}
                color="amber"
              />

              {/* Card 7: Returns & Refunds */}
              <StatCard
                title={t('dashboard.salesReturns')}
                value={formatCurrency(summary.returns)}
                changeLabel={t('dashboard.subtractedFromNetSales')}
                icon={<TrendingDown size={22} />}
                color={summary.returns > 0 ? 'red' : 'blue'}
              />

              {/* Card 8: Pending / Voided / Cancelled */}
              <StatCard
                title={t('dashboard.pendingAndVoids')}
                value={t('dashboard.pendingVoidCount', {
                  pending: formatNumber(summary.pendingOrders ?? 0),
                  voided: formatNumber(summary.voidedOrders + summary.cancelledOrders),
                })}
                changeLabel={t('dashboard.pendingNotCounted')}
                icon={<Clock size={22} />}
                color={summary.pendingOrders ? 'amber' : 'blue'}
              />
            </>
          )}
        </div>
      </div>

      {/* ── AI Sales Forecasting & Operational Intelligence ──────────────── */}
      <div className="space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 className="text-sm font-semibold uppercase tracking-wider text-gray-500 dark:text-gray-500 flex items-center gap-2">
            <Sparkles size={16} className="text-purple-600" />
            {t('dashboard.aiSalesForecastingTitle')}
          </h2>
          {forecast && (
            <span className="text-xs text-gray-500">
              {t('dashboard.forecastModelMeta', {
                model: forecast.algorithm ?? t('dashboard.none'),
                days: formatNumber(forecast.historyDays),
                orders: formatNumber(forecast.observationCount),
              })}
            </span>
          )}
        </div>

        {operationalForecastQuery.isLoading ? (
          <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
            {Array.from({ length: 3 }).map((_, i) => (
              <StatCardSkeleton key={i} />
            ))}
          </div>
        ) : forecast ? (
          <>
            {/* Forecast Projection KPI Cards */}
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
              <Card className="border-l-4 border-l-blue-500">
                <CardContent className="p-4">
                  <p className="text-xs font-medium text-gray-500 dark:text-gray-500">
                    {t('dashboard.expectedRemainingToday')}
                  </p>
                  <p className="mt-1 text-xl font-bold text-gray-900 dark:text-gray-100 font-mono">
                    {formatCurrency(forecast.expectedRemainderToday)}
                  </p>
                  <p className="mt-1 text-xs text-blue-600 dark:text-blue-400 flex items-center gap-1">
                    <Clock size={12} /> {t('dashboard.moreOrdersExpected', { count: formatNumber(forecast.expectedRemainderTodayOrders) })}
                  </p>
                </CardContent>
              </Card>

              <Card className="border-l-4 border-l-indigo-500">
                <CardContent className="p-4">
                  <p className="text-xs font-medium text-gray-500 dark:text-gray-500">
                    {t('dashboard.projectedFullDayTotal')}
                  </p>
                  <p className="mt-1 text-xl font-bold text-gray-900 dark:text-gray-100 font-mono">
                    {formatCurrency(forecast.expectedTodayTotal)}
                  </p>
                  <p className="mt-1 text-xs text-gray-500">
                    {t('dashboard.observedSoFar', { amount: formatCurrency(forecast.todaySalesSoFar) })}
                  </p>
                </CardContent>
              </Card>

              <Card className="border-l-4 border-l-emerald-500">
                <CardContent className="p-4">
                  <p className="text-xs font-medium text-gray-500 dark:text-gray-500">
                    {t('dashboard.nextBusinessDayForecast')}
                  </p>
                  <p className="mt-1 text-xl font-bold text-gray-900 dark:text-gray-100 font-mono">
                    {formatCurrency(forecast.expectedNextDaySales)}
                  </p>
                  <p className="mt-1 text-xs text-emerald-600 dark:text-emerald-400">
                    {t('dashboard.targetCompletedOrders', { count: formatNumber(forecast.expectedNextDayOrders) })}
                  </p>
                </CardContent>
              </Card>

              <Card className="border-l-4 border-l-purple-500">
                <CardContent className="p-4">
                  <p className="text-xs font-medium text-gray-500 dark:text-gray-500">
                    {t('dashboard.aovBenchmark')}
                  </p>
                  <p className="mt-1 text-xl font-bold text-gray-900 dark:text-gray-100 font-mono">
                    {formatCurrency(forecast.currentAov ?? 0)}
                  </p>
                  <p className="mt-1 text-xs text-gray-500">
                    {t('dashboard.historicalBaseline', { amount: formatCurrency(forecast.expectedAov ?? 0) })}
                  </p>
                </CardContent>
              </Card>
            </div>

            {/* AI Explanations & Operational Recommendations */}
            <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
              <Card>
                <CardHeader>
                  <h3 className="font-semibold text-gray-800 dark:text-gray-200 flex items-center gap-2">
                    <Sparkles size={16} className="text-purple-600" />
                    {t('dashboard.aiShiftAnalysisTitle')}
                  </h3>
                </CardHeader>
                <CardContent className="space-y-3 text-sm">
                  {/*
                    The AI block is optional: the backend omits it entirely when
                    no provider is configured and it has nothing deterministic
                    to fall back on. Reading through it unconditionally threw
                    "Cannot read properties of undefined" and took the entire
                    dashboard down with it. When it is absent the cards below
                    simply do not appear, and the reason is stated.
                  */}
                  {!forecast.aiInsights ? (
                    <p className="text-xs text-gray-500 dark:text-gray-500">
                      {t('dashboard.noWrittenAnalysis')}
                    </p>
                  ) : (
                    <>
                  <div className="rounded-lg bg-blue-50/70 p-3 dark:bg-blue-950/20">
                    <p className="font-medium text-blue-900 dark:text-blue-300 text-xs">
                      {t('dashboard.baselinePerformance')}
                    </p>
                    <p className="mt-0.5 text-xs text-blue-800 dark:text-blue-200">
                      {forecast.aiInsights.baselineComparison}
                    </p>
                  </div>

                  <div className="rounded-lg bg-purple-50/70 p-3 dark:bg-purple-950/20">
                    <p className="font-medium text-purple-900 dark:text-purple-300 text-xs">
                      {t('dashboard.peakRushHours')}
                    </p>
                    <p className="mt-0.5 text-xs text-purple-800 dark:text-purple-200">
                      {forecast.aiInsights.peakHoursExplanation}
                    </p>
                  </div>

                  <div className="rounded-lg bg-emerald-50/70 p-3 dark:bg-emerald-950/20">
                    <p className="font-medium text-emerald-900 dark:text-emerald-300 text-xs">
                      {t('dashboard.highVelocityDemand')}
                    </p>
                    <p className="mt-0.5 text-xs text-emerald-800 dark:text-emerald-200">
                      {forecast.aiInsights.productDemandExplanation}
                    </p>
                  </div>

                  <div className="rounded-lg bg-amber-50/70 p-3 dark:bg-amber-950/20">
                    <p className="font-medium text-amber-900 dark:text-amber-300 text-xs">
                      {t('dashboard.actionableCashierRec')}
                    </p>
                    <p className="mt-0.5 text-xs text-amber-800 dark:text-amber-200">
                      {forecast.aiInsights.operationalRecommendation}
                    </p>
                  </div>

                  <p className="text-[11px] text-gray-500 italic">
                    {t('dashboard.reliabilityLabel', { status: forecast.aiInsights.decisionReadiness ?? '' })}
                    {forecast.aiInsights.aiEnriched === false && ` ${t('dashboard.deterministicNote')}`}
                  </p>
                    </>
                  )}
                </CardContent>
              </Card>

              {/* Product Demand Velocity Trends */}
              <Card>
                <CardHeader>
                  <div className="flex items-center justify-between">
                    <h3 className="font-semibold text-gray-800 dark:text-gray-200 flex items-center gap-2">
                      <TrendingUp size={16} className="text-emerald-600" />
                      {t('dashboard.trendingItemsTitle')}
                    </h3>
                    <span className="text-xs text-gray-500">{t('dashboard.velocity14Day')}</span>
                  </div>
                </CardHeader>
                <CardContent>
                  {(!forecast.productTrends || forecast.productTrends.length === 0) ? (
                    <p className="py-6 text-center text-xs text-gray-500">
                      {t('dashboard.productTrendHistoryEmpty')}
                    </p>
                  ) : (
                    <div className="space-y-2.5 max-h-[300px] overflow-y-auto pr-1">
                      {forecast.productTrends.map((p) => (
                        <div
                          key={p.productId}
                          className="flex items-center justify-between rounded-lg border border-gray-100 p-2.5 text-xs dark:border-gray-800 hover:bg-gray-50 dark:hover:bg-gray-800/50"
                        >
                          <div>
                            <p className="font-medium text-gray-900 dark:text-gray-100">
                              {p.name}
                            </p>
                            <p className="text-[11px] font-mono text-gray-500">
                              {t('dashboard.skuVelocityLine', {
                                sku: p.sku,
                                recent: formatNumber(p.unitsSoldRecent),
                                prior: formatNumber(p.unitsSoldPrior),
                              })}
                            </p>
                          </div>
                          <Badge
                            variant={
                              p.direction === 'INCREASING'
                                ? 'success'
                                : p.direction === 'DECREASING'
                                ? 'danger'
                                : 'default'
                            }
                          >
                            {p.direction === 'INCREASING'
                              ? t('dashboard.highDemandBadge')
                              : p.direction === 'DECREASING'
                                ? t('dashboard.slowingBadge')
                                : t('dashboard.steadyBadge')}
                            {p.trendPercent
                              ? ` (${p.trendPercent > 0 ? '+' : ''}${formatNumber(p.trendPercent, {
                                  maximumFractionDigits: 0,
                                })}%)`
                              : ''}
                          </Badge>
                        </div>
                      ))}
                    </div>
                  )}
                </CardContent>
              </Card>
            </div>
          </>
        ) : null}
      </div>

      {/* ── Charts: Intraday Hourly Sales & Payment Breakdown ──────────── */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        {/* Hourly sales distribution chart */}
        <Card className="lg:col-span-2">
          <CardHeader>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h3 className="font-semibold text-gray-800 dark:text-gray-200 flex items-center gap-2">
                <Clock size={16} className="text-blue-500" />
                {t('dashboard.hourlySalesTitle')}
              </h3>
              {forecast?.peakHours && forecast.peakHours.length > 0 && (
                <span className="text-xs text-purple-600 dark:text-purple-400 font-medium">
                  {t('dashboard.peakTimes', { hours: forecast.peakHours.join(', ') })}
                </span>
              )}
            </div>
          </CardHeader>
          <CardContent>
            <div className="h-64 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={hourlyData} margin={{ top: 10, right: 10, left: -10, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" vertical={false} opacity={0.3} />
                  <XAxis dataKey="hour" fontSize={11} tickLine={false} />
                  <YAxis fontSize={11} tickLine={false} tickFormatter={(v) => `${v}`} />
                  <Tooltip
                    formatter={(val: any, name: any) => [
                      formatCurrency(Number(val)),
                      name === 'actualSales' ? t('dashboard.todaysSalesSeries') : t('dashboard.historicalHourlyAvg'),
                    ]}
                  />
                  <Legend wrapperStyle={{ fontSize: '12px', paddingTop: '10px' }} />
                  <Bar
                    dataKey="actualSales"
                    name={t('dashboard.todaysSalesSeries')}
                    fill="#3b82f6"
                    radius={[4, 4, 0, 0]}
                  />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </CardContent>
        </Card>

        {/* Payment Methods Distribution */}
        <Card>
          <CardHeader>
            <h3 className="font-semibold text-gray-800 dark:text-gray-200 flex items-center gap-2">
              <CreditCard size={16} className="text-emerald-500" />
              {t('dashboard.paymentMethods')}
            </h3>
          </CardHeader>
          <CardContent>
            {paymentData.length === 0 ? (
              <p className="py-16 text-center text-xs text-gray-500">
                {t('dashboard.noPaymentTransactionsToday')}
              </p>
            ) : (
              <div className="space-y-4">
                <div className="h-44 w-full">
                  <ResponsiveContainer width="100%" height="100%">
                    <PieChart>
                      <Pie
                        data={paymentData}
                        dataKey="value"
                        nameKey="name"
                        cx="50%"
                        cy="50%"
                        innerRadius={40}
                        outerRadius={70}
                        paddingAngle={4}
                      >
                        {paymentData.map((entry, index) => (
                          <Cell key={`cell-${index}`} fill={entry.color} />
                        ))}
                      </Pie>
                      <Tooltip formatter={(val: any) => [formatCurrency(Number(val)), t('POS.total')]} />
                    </PieChart>
                  </ResponsiveContainer>
                </div>
                <div className="space-y-1.5 text-xs">
                  {paymentData.map((p) => (
                    <div key={p.name} className="flex items-center justify-between">
                      <div className="flex items-center gap-2">
                        <span
                          className="h-2.5 w-2.5 rounded-full"
                          style={{ backgroundColor: p.color }}
                        />
                        <span className="text-gray-700 dark:text-gray-300">{p.name}</span>
                      </div>
                      <span className="font-mono font-medium text-gray-900 dark:text-gray-100">
                        {formatCurrency(p.value)}
                      </span>
                    </div>
                  ))}
                </div>
              </div>
            )}
          </CardContent>
        </Card>
      </div>

      {/* ── 7-Day Forward Horizon Forecast ──────────────────────────────── */}
      {forecast?.next7DaysDailyForecast && forecast.next7DaysDailyForecast.length > 0 && (
        <Card>
          <CardHeader>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h3 className="font-semibold text-gray-800 dark:text-gray-200 flex items-center gap-2">
                <Calendar size={16} className="text-blue-600" />
                {t('dashboard.sevenDayTrajectoryTitle')}
              </h3>
              <span className="text-xs text-gray-500">{t('dashboard.deterministicHoltWinters')}</span>
            </div>
          </CardHeader>
          <CardContent>
            <div className="h-60 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <LineChart
                  data={forecast.next7DaysDailyForecast ?? []}
                  margin={{ top: 10, right: 20, left: -10, bottom: 0 }}
                >
                  <CartesianGrid strokeDasharray="3 3" vertical={false} opacity={0.3} />
                  <XAxis dataKey="date" fontSize={11} tickLine={false} />
                  <YAxis fontSize={11} tickLine={false} />
                  <Tooltip
                    formatter={(val: any, name: any) => [
                      formatCurrency(Number(val)),
                      name === 'expectedSales'
                        ? t('dashboard.expectedSalesSeries')
                        : name === 'upperBound'
                        ? t('dashboard.upperBoundSeries')
                        : t('dashboard.lowerBoundSeries'),
                    ]}
                  />
                  <Legend wrapperStyle={{ fontSize: '12px' }} />
                  <Line
                    type="monotone"
                    dataKey="upperBound"
                    name={t('dashboard.upperBoundSeries')}
                    stroke="#93c5fd"
                    strokeDasharray="3 3"
                    dot={false}
                  />
                  <Line
                    type="monotone"
                    dataKey="expectedSales"
                    name={t('dashboard.expectedSalesSeries')}
                    stroke="#2563eb"
                    strokeWidth={2}
                    dot={{ r: 3 }}
                  />
                  <Line
                    type="monotone"
                    dataKey="lowerBound"
                    name={t('dashboard.lowerBoundSeries')}
                    stroke="#93c5fd"
                    strokeDasharray="3 3"
                    dot={false}
                  />
                </LineChart>
              </ResponsiveContainer>
            </div>
          </CardContent>
        </Card>
      )}

      {/* ── Exact Sales Order Table (Cashier Scoped) ────────────────────── */}
      <div>
        <SalesOrderTable
          limit={10}
          defaultFromDate={todayStr}
          defaultToDate={todayStr}
          title={t('dashboard.todaysShiftSalesOrders')}
        />
      </div>
    </div>
  );
}
