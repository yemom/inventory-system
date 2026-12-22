'use client';
import React, { useEffect, useMemo, useState } from 'react';
import Link from 'next/link';
import { useQuery, keepPreviousData } from '@tanstack/react-query';
import {
  ChevronLeft,
  ChevronRight,
  Loader2,
  RefreshCw,
  Receipt,
  Search,
} from 'lucide-react';
import { Card, CardContent, CardHeader } from '@/components/ui/Card';
import Badge from '@/components/ui/Badge';
import EmptyState from '@/components/ui/EmptyState';
import { salesApi } from '@/lib/api/salesApi';
import { useAuth } from '@/lib/auth/AuthProvider';
import { useLocale, getDisplayLabel } from '@/i18n';

/**
 * The actual orders, as they were recorded.
 *
 * <p>The summary cards above answer "how did today go". This answers "which
 * orders, exactly" — because a total nobody can trace back to individual rows is
 * a number to be believed rather than checked, and a cashier disputing a shift
 * needs the rows, not the aggregate.
 *
 * <p>Search, status and payment filters are sent to the server, so paging stays
 * correct: filtering ten thousand rows down to four in the browser would mean
 * downloading all ten thousand to show one page. The rows returned are already
 * the caller's to see — a cashier's list is scoped to their own orders by the
 * backend, and the header says which scope was applied rather than implying one.
 *
 * <p>Every field degrades honestly. An order with no branch recorded shows a
 * dash, because `branch` is free text on the user and genuinely can be absent;
 * inventing one would put a name against a transaction that never had it.
 */
export default function SalesOrderTable({
  limit = 8,
  defaultFromDate = '',
  defaultToDate = '',
  title,
}: {
  limit?: number;
  defaultFromDate?: string;
  defaultToDate?: string;
  title?: string;
}) {
  const { hasPermission, user } = useAuth();
  const { t, formatCurrency, formatDate, formatNumber } = useLocale();
  const formatDateTime = (value?: string | null) =>
    value ? formatDate(value, { dateStyle: 'medium', timeStyle: 'short' }) : '—';
  const maySeeEveryone = hasPermission('SALES_REPORT_VIEW');
  const resolvedTitle = title ?? t('dashboard.recentOrders');

  const [term, setTerm] = useState('');
  const [debounced, setDebounced] = useState('');
  const [status, setStatus] = useState('');
  const [paymentStatus, setPaymentStatus] = useState('');
  const [fromDate, setFromDate] = useState(defaultFromDate);
  const [toDate, setToDate] = useState(defaultToDate);
  const [page, setPage] = useState(0);

  // Debounced so that typing a customer name is one request, not one per key.
  useEffect(() => {
    const handle = setTimeout(() => setDebounced(term.trim()), 350);
    return () => clearTimeout(handle);
  }, [term]);

  // A new filter starts at the first page: staying on page 7 of a result set
  // that now has one page shows an empty table with no obvious reason.
  useEffect(() => {
    setPage(0);
  }, [debounced, status, paymentStatus, fromDate, toDate]);

  const query = useQuery({
    queryKey: ['sales', 'dashboard-page', debounced, status, paymentStatus, fromDate, toDate, page, limit],
    queryFn: () =>
      salesApi.page({
        page,
        size: limit,
        sort: 'createdAt,desc',
        search: debounced || undefined,
        status: status || undefined,
        paymentStatus: paymentStatus || undefined,
        from: fromDate || undefined,
        to: toDate || undefined,
      }),
    // Keeps the previous page on screen while the next loads, so paging does
    // not flash an empty table between requests.
    placeholderData: keepPreviousData,
    staleTime: 30_000,
    retry: false,
  });

  const data = query.data;
  const totalPages = data?.totalPages ?? 0;
  const showingFrom = data && data.totalElements > 0 ? data.number * limit + 1 : 0;
  const showingTo = data ? Math.min((data.number + 1) * limit, data.totalElements) : 0;

  const scopeNote = useMemo(() => {
    if (maySeeEveryone) return t('dashboard.everyOrderInBusiness');
    return user?.fullName
      ? t('dashboard.onlyYourOrdersWithName', { name: user.fullName })
      : t('dashboard.onlyYourOrders');
  }, [maySeeEveryone, user?.fullName, t]);

  return (
    <Card>
      <CardHeader>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 className="font-semibold text-gray-800 dark:text-gray-200 flex items-center gap-2">
            <Receipt size={16} className="text-blue-500" />
            {resolvedTitle}
          </h2>
          <div className="flex flex-wrap items-center gap-2">
            <label className="sr-only" htmlFor="dash-order-search">
              {t('sales.searchOrders')}
            </label>
            <div className="relative">
              <Search
                size={14}
                className="absolute left-2.5 top-1/2 -translate-y-1/2 text-gray-500"
                aria-hidden="true"
              />
              <input
                id="dash-order-search"
                type="search"
                value={term}
                onChange={(e) => setTerm(e.target.value)}
                placeholder={t('dashboard.orderNumberOrCustomer')}
                className="w-48 sm:w-56 rounded-lg border border-gray-300 dark:border-gray-600 bg-white dark:bg-gray-800 py-1.5 pl-8 pr-3 text-sm text-gray-900 dark:text-gray-100 focus:outline-none focus:ring-2 focus:ring-blue-500"
              />
            </div>

            <div className="flex items-center gap-1 text-xs text-gray-500">
              <input
                type="date"
                value={fromDate}
                onChange={(e) => setFromDate(e.target.value)}
                title={t('dashboard.filterFromDate')}
                aria-label={t('dashboard.filterFromDate')}
                className="rounded-lg border border-gray-300 dark:border-gray-600 bg-white dark:bg-gray-800 px-2 py-1.5 text-xs text-gray-900 dark:text-gray-100"
              />
              <span>–</span>
              <input
                type="date"
                value={toDate}
                onChange={(e) => setToDate(e.target.value)}
                title={t('dashboard.filterToDate')}
                aria-label={t('dashboard.filterToDate')}
                className="rounded-lg border border-gray-300 dark:border-gray-600 bg-white dark:bg-gray-800 px-2 py-1.5 text-xs text-gray-900 dark:text-gray-100"
              />
              {(fromDate || toDate) && (
                <button
                  type="button"
                  onClick={() => { setFromDate(''); setToDate(''); }}
                  className="text-xs text-blue-600 hover:underline px-1"
                >
                  {t('dashboard.reset')} </button>
              )}
            </div>

            <label className="sr-only" htmlFor="dash-order-status">
              {t('dashboard.filterByOrderStatus')}
            </label>
            <select
              id="dash-order-status"
              value={status}
              onChange={(e) => setStatus(e.target.value)}
              className="rounded-lg border border-gray-300 dark:border-gray-600 bg-white dark:bg-gray-800 px-2 py-1.5 text-sm text-gray-900 dark:text-gray-100"
            >
              <option value="">{t('dashboard.allStatuses')}</option>
              <option value="PAID">{t('common.paid')}</option>
              <option value="PENDING">{t('common.pending')}</option>
              <option value="CANCELLED">{t('common.cancelled')}</option>
            </select>
            <label className="sr-only" htmlFor="dash-order-payment">
              {t('dashboard.filterByPaymentStatus')}
            </label>
            <select
              id="dash-order-payment"
              value={paymentStatus}
              onChange={(e) => setPaymentStatus(e.target.value)}
              className="rounded-lg border border-gray-300 dark:border-gray-600 bg-white dark:bg-gray-800 px-2 py-1.5 text-sm text-gray-900 dark:text-gray-100"
            >
              <option value="">{t('dashboard.allPayments')}</option>
              <option value="PAID">{t('common.paid')}</option>
              <option value="UNPAID">{t('sales.unpaid')}</option>
            </select>
            <button
              type="button"
              onClick={() => query.refetch()}
              disabled={query.isFetching}
              aria-label={t('dashboard.refreshOrders')}
              className="rounded-lg border border-gray-300 dark:border-gray-600 p-1.5 text-gray-600 dark:text-gray-300 hover:bg-gray-50 dark:hover:bg-gray-700 disabled:opacity-50"
            >
              <RefreshCw
                size={14}
                className={query.isFetching ? 'animate-spin' : undefined}
                aria-hidden="true"
              />
            </button>
          </div>
        </div>
        <p className="mt-1 text-xs text-gray-500 dark:text-gray-500">{scopeNote}</p>
      </CardHeader>

      <CardContent>
        {query.isLoading && (
          <div
            className="flex items-center justify-center gap-2 py-8 text-sm text-gray-500"
            role="status"
          >
            <Loader2 size={16} className="animate-spin" aria-hidden="true" /> {t('dashboard.loadingOrders')}
          </div>
        )}

        {query.error && (
          <div
            role="alert"
            className="rounded-lg border border-amber-200 bg-amber-50 dark:border-amber-800 dark:bg-amber-900/20 px-4 py-3 text-sm text-amber-800 dark:text-amber-200"
          >
            <p className="font-medium">{t('dashboard.ordersLoadError')}</p>
            <button
              type="button"
              onClick={() => query.refetch()}
              className="mt-2 text-xs font-medium underline"
            >
              {t('common.tryAgain')}
            </button>
          </div>
        )}

        {!query.isLoading && !query.error && data && data.content.length === 0 && (
          <EmptyState
            icon={<Receipt size={20} />}
            title={t('dashboard.noOrdersMatch')}
            message={
              debounced || status || paymentStatus
                ? t('dashboard.noOrdersMatchFilters')
                : maySeeEveryone
                  ? t('dashboard.noOrdersRecordedYet')
                  : t('dashboard.noOrdersRecordedByYou')
            }
          />
        )}

        {!query.isLoading && !query.error && data && data.content.length > 0 && (
          <>
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <caption className="sr-only">
                  {t('dashboard.ordersTableCaption')}
                </caption>
                <thead>
                  <tr className="border-b border-gray-200 dark:border-gray-700 text-left text-xs uppercase tracking-wide text-gray-500 dark:text-gray-500">
                    <th scope="col" className="py-2 pr-3">{t('sales.order')}</th>
                    <th scope="col" className="py-2 pr-3">{t('sales.date')}</th>
                    <th scope="col" className="py-2 pr-3">{t('sales.customer')}</th>
                    {maySeeEveryone && <th scope="col" className="py-2 pr-3">{t('sales.cashier')}</th>}
                    <th scope="col" className="py-2 pr-3 text-right">{t('sales.items')}</th>
                    <th scope="col" className="py-2 pr-3 text-right">{t('POS.total')}</th>
                    <th scope="col" className="py-2 pr-3">{t('sales.payment')}</th>
                    <th scope="col" className="py-2">{t('common.status')}</th>
                  </tr>
                </thead>
                <tbody>
                  {data.content.map((order) => (
                    <tr
                      key={order.id}
                      className="border-b border-gray-100 dark:border-gray-700 last:border-0 hover:bg-gray-50 dark:hover:bg-gray-700/40"
                    >
                      <th scope="row" className="py-2 pr-3 text-left font-medium">
                        <Link
                          href={`/sales/${order.id}`}
                          className="text-blue-600 dark:text-blue-400 hover:underline"
                        >
                          {order.orderNumber ?? order.reference ?? `#${order.id}`}
                        </Link>
                        {order.branch?.name ? (
                          <span className="block text-xs font-normal text-gray-500">
                            {order.branch.name}
                          </span>
                        ) : order.warehouseName ? (
                          // The branch is free text on the cashier's account and
                          // is often blank on older records. The warehouse the
                          // stock left is always there for a sale that moved
                          // goods, so it is what fills the line instead.
                          <span className="block text-xs font-normal text-gray-500">
                            {order.warehouseName}
                          </span>
                        ) : null}
                      </th>
                      <td className="py-2 pr-3 text-gray-600 dark:text-gray-300 whitespace-nowrap">
                        {order.createdAt ? formatDateTime(order.createdAt) : '—'}
                      </td>
                      <td className="py-2 pr-3 text-gray-600 dark:text-gray-300">
                        {order.customerName || '—'}
                      </td>
                      {maySeeEveryone && (
                        <td className="py-2 pr-3 text-gray-600 dark:text-gray-300">
                          {order.cashier?.name || '—'}
                        </td>
                      )}
                      <td className="py-2 pr-3 text-right tabular-nums text-gray-600 dark:text-gray-300">
                        {order.items?.length ?? 0}
                      </td>
                      <td className="py-2 pr-3 text-right font-mono text-gray-900 dark:text-gray-100">
                        {formatCurrency(order.total ?? order.finalAmount ?? order.totalAmount ?? 0)}
                      </td>
                      <td className="py-2 pr-3">
                        <span className="text-xs text-gray-600 dark:text-gray-300">
                          {order.paymentMethod ?? '—'}
                        </span>
                      </td>
                      <td className="py-2">
                        <StatusBadge
                          orderStatus={order.status}
                          paymentStatus={order.paymentStatus}
                        />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div className="mt-3 flex items-center justify-between text-xs text-gray-500 dark:text-gray-500">
              <span>
                {data.totalElements > 0
                  ? t(
                      data.totalElements === 1
                        ? 'dashboard.showingOrdersRange_one'
                        : 'dashboard.showingOrdersRange',
                      {
                        from: formatNumber(showingFrom),
                        to: formatNumber(showingTo),
                        total: formatNumber(data.totalElements),
                      },
                    )
                  : t('common.showingRange', { start: 0, end: 0, count: 0 })}
              </span>
              {totalPages > 1 && (
                <span className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={() => setPage((p) => Math.max(0, p - 1))}
                    disabled={page === 0}
                    aria-label={t('dashboard.previousPageOfOrders')}
                    className="rounded-md border border-gray-300 dark:border-gray-600 p-1 disabled:opacity-40 hover:bg-gray-50 dark:hover:bg-gray-700"
                  >
                    <ChevronLeft size={14} aria-hidden="true" />
                  </button>
                  <span className="tabular-nums">
                    {t('dashboard.pageOf', {
                      page: formatNumber(page + 1),
                      total: formatNumber(totalPages),
                    })}
                  </span>
                  <button
                    type="button"
                    onClick={() => setPage((p) => Math.min(totalPages - 1, p + 1))}
                    disabled={page >= totalPages - 1}
                    aria-label={t('dashboard.nextPageOfOrders')}
                    className="rounded-md border border-gray-300 dark:border-gray-600 p-1 disabled:opacity-40 hover:bg-gray-50 dark:hover:bg-gray-700"
                  >
                    <ChevronRight size={14} aria-hidden="true" />
                  </button>
                </span>
              )}
            </div>
          </>
        )}
      </CardContent>
    </Card>
  );
}

/**
 * Order status and payment status shown together.
 *
 * <p>Two different facts that are easy to conflate: an order can be PAID and
 * still be awaiting approval, and an order can be PENDING because its payment
 * cleared but nobody approved it yet. Collapsing them into one colour would hide
 * exactly the case worth noticing.
 */
function StatusBadge({
  orderStatus,
  paymentStatus,
}: {
  orderStatus?: string | null;
  paymentStatus?: string | null;
}) {
  const { t } = useLocale();
  const order = (orderStatus ?? 'UNKNOWN').toUpperCase();
  const payment = (paymentStatus ?? 'UNKNOWN').toUpperCase();

  if (order === 'CANCELLED') return <Badge variant="danger">{t('common.cancelled')}</Badge>;
  if (payment !== 'PAID') {
    return (
      <Badge variant="warning">
        {order === 'PENDING' ? t('common.pending') : getDisplayLabel(payment, t)}
      </Badge>
    );
  }
  return <Badge variant="success">{t('common.paid')}</Badge>;
}