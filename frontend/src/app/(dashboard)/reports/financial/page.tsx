'use client';
import { useLocale } from '@/i18n';

import React from 'react';
import { ArrowDownRight, ArrowUpRight, Wallet } from 'lucide-react';
import ReportScreen from '@/components/reports/ReportScreen';
import StatCard from '@/components/ui/StatCard';
import { formatCurrency } from '@/lib/utils';

/**
 * Income, expenses and cash flow.
 *
 * <h2>Why this screen is a ledger and not a calculation</h2>
 *
 * <p>It used to sum two lists in the browser: payments filtered by a
 * {@code type} field reading "received" or "made", and expenses filtered by
 * date. Both figures were therefore only as complete as the pages of those
 * lists that had loaded, and the expense side counted claims that had never
 * been approved — a pending claim is not yet a cost.
 *
 * <p>Both now come from completed payment records and approved expenses, read
 * server-side across every page. The distinction matters: an unpaid invoice is
 * not a cash movement, so it appears in receivables instead of here, and an
 * order placed but not received is neither stock nor a payment.
 */
export default function FinancialReportPage() {
  const { t } = useLocale();
  return (
    <ReportScreen
      title={t('reports.incomeCashFlow')}
      subtitle={t('reports.moneyActuallyReceivedAndActually')}
      report="cash-flow"
      columns={[
        { key: 'date', label: t('accounting.date') },
        { key: 'reference', label: t('common.reference') },
        { key: 'direction', label: t('inventory.direction') },
        { key: 'partyType', label: t('reports.partyType') },
        { key: 'party', label: t('reports.party') },
        { key: 'document', label: t('reports.against') },
        { key: 'method', label: t('reports.channel') },
        { key: 'amount', label: t('common.amount'), money: true },
        { key: 'bankReference', label: t('reports.bankReference') },
      ]}
      summary={(payload) => {
        const totals = payload.totals ?? {};
        const cashIn = Number(totals.cashIn ?? 0);
        const cashOut = Number(totals.cashOut ?? 0);
        return (
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            <StatCard
              title={t('reports.cashIn')}
              value={formatCurrency(cashIn)}
              changeLabel="collections recorded"
              color="emerald"
              icon={<ArrowUpRight size={20} />}
            />
            <StatCard
              title={t('reports.paidToSuppliers')}
              value={formatCurrency(Number(totals.cashOutPayments ?? 0))}
              changeLabel="supplier payments recorded"
              color="blue"
              icon={<ArrowDownRight size={20} />}
            />
            <StatCard
              title={t('reports.operatingExpenses')}
              value={formatCurrency(Number(totals.operatingExpenses ?? 0))}
              changeLabel="approved claims only"
              color="amber"
              icon={<ArrowDownRight size={20} />}
            />
            <StatCard
              title={t('reports.netCashFlow')}
              value={formatCurrency(Number(totals.netCashFlow ?? 0))}
              changeLabel={`${formatCurrency(cashOut)} out of ${formatCurrency(cashIn)} in`}
              color={cashIn - cashOut >= 0 ? 'emerald' : 'red'}
              icon={<Wallet size={20} />}
            />
          </div>
        );
      }}
    />
  );
}