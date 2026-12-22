'use client';
import { useLocale } from '@/i18n';

import React from 'react';
import ReportScreen from '@/components/reports/ReportScreen';
import StatCard from '@/components/ui/StatCard';
import { formatCurrency } from '@/lib/utils';

/**
 * Purchases and supplier balances.
 *
 * <p>Shows units ordered against units received side by side, because those are
 * not the same thing and the gap is the thing worth seeing. An order placed is
 * not stock and not yet a payable; an order received is both. The outstanding
 * balance column is therefore a balance on goods in hand, not a sum of
 * everything ever ordered.
 */
export default function PurchasesReportPage() {
  const { t, formatNumber } = useLocale();
  return (
    <ReportScreen
      title={t('navigation.purchases')}
      subtitle={t('purchases.whatWasOrderedAgainstWhat')}
      report="purchases-detail"
      columns={[
        { key: 'order', label: t('manufacturing.order') },
        { key: 'date', label: t('accounting.date') },
        { key: 'supplier', label: t('finance.supplier') },
        { key: 'status', label: t('common.status') },
        { key: 'paymentStatus', label: t('purchases.payment') },
        { key: 'total', label: t('finance.ordered'), money: true },
        { key: 'paid', label: t('common.paid'), money: true },
        { key: 'balanceDue', label: t('purchases.balanceDue'), money: true },
        { key: 'unitsOrdered', label: t('purchases.unitsOrdered'), numeric: true },
        { key: 'unitsReceived', label: t('purchases.unitsReceived'), numeric: true },
        { key: 'unitsOutstanding', label: t('purchases.stillToCome'), numeric: true },
        { key: 'dueDate', label: t('finance.due') },
      ]}
      summary={(payload) => {
        const totals = payload.totals ?? {};
        const rows: any[] = payload.rows ?? [];
        const received = rows.reduce(
          (sum, r) => sum + Number(r.unitsReceived ?? 0),
          0,
        );
        const ordered = rows.reduce(
          (sum, r) => sum + Number(r.unitsOrdered ?? 0),
          0,
        );
        return (
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            <StatCard
              title={t('purchases.orderedValue')}
              value={formatCurrency(Number(totals.orderedValue ?? 0))}
              changeLabel="committed to suppliers"
              color="blue"
            />
            <StatCard
              title={t('purchases.unitsReceived2')}
              value={formatNumber(received)}
              changeLabel={
                ordered > 0
                  ? `${((received / ordered) * 100).toFixed(0)}% of what was ordered`
                  : 'nothing ordered'
              }
              color="emerald"
            />
            <StatCard
              title={t('purchases.balanceDue2')}
              value={formatCurrency(Number(totals.outstandingBalance ?? 0))}
              changeLabel="on goods already received"
              color="red"
            />
            <StatCard
              title={t('navigation.purchaseOrders')}
              value={String(rows.length)}
              changeLabel="in this period"
              color="purple"
            />
          </div>
        );
      }}
    />
  );
}