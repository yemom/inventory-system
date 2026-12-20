'use client';
import { useLocale } from '@/i18n';

import React from 'react';
import { TrendingUp } from 'lucide-react';
import ReportScreen from '@/components/reports/ReportScreen';
import StatCard from '@/components/ui/StatCard';
import { formatCurrency } from '@/lib/utils';

/**
 * Sales and gross profit.
 *
 * <p>The cost column here is the cost recorded on each sale line at the moment
 * the sale happened. That is the whole reason this screen reads the backend
 * rather than listing orders and subtracting today's purchase price: a price
 * change must not be able to rewrite what a month was worth.
 *
 * <p>Revenue is shown net of approved returns and excludes sales tax. Tax
 * collected is money held on behalf of the authority, not income, so including
 * it here would inflate every margin on the page.
 */
export default function SalesReportPage() {
  const { t, formatNumber } = useLocale();
  return (
    <ReportScreen
      title={t('sales.salesGrossProfit')}
      subtitle={t('sales.revenueCostOfGoodsAnd')}
      report="sales-detail"
      initialRange={() => {
        const to = new Date();
        const from = new Date();
        from.setDate(from.getDate() - 29);
        const iso = (d: Date) => d.toISOString().slice(0, 10);
        return { from: iso(from), to: iso(to) };
      }}
      columns={[
        { key: 'order', label: t('manufacturing.order') },
        { key: 'date', label: t('accounting.date') },
        { key: 'customer', label: t('CRM.customer') },
        { key: 'warehouse', label: t('inventory.warehouse') },
        { key: 'gross', label: t('payroll.gross'), money: true },
        { key: 'discount', label: t('POS.discount'), money: true },
        { key: 'net', label: t('sales.netSales'), money: true },
        { key: 'tax', label: t('POS.tax'), money: true },
        { key: 'cogs', label: t('sales.cost'), money: true },
        { key: 'grossProfit', label: t('sales.grossProfit'), money: true },
        { key: 'paymentStatus', label: t('purchases.payment') },
      ]}
      summary={(payload) => {
        const totals = payload.totals ?? {};
        const netSales = Number(totals.netSales ?? 0);
        const grossProfit = Number(totals.grossProfit ?? 0);
        return (
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            <StatCard
              title={t('accounting.netSales')}
              value={formatCurrency(netSales)}
              changeLabel="after approved returns"
              color="blue"
            />
            <StatCard
              title={t('accounting.costOfGoodsSold')}
              value={formatCurrency(Number(totals.costOfGoodsSold ?? 0))}
              changeLabel="cost frozen at time of sale"
              color="amber"
            />
            <StatCard
              title={t('accounting.grossProfit')}
              value={formatCurrency(grossProfit)}
              change={
                netSales > 0 ? (grossProfit / netSales) * 100 : undefined
              }
              changeLabel="gross margin"
              color="emerald"
              icon={<TrendingUp size={20} />}
            />
            <StatCard
              title={t('sales.unitsSold')}
              value={formatNumber(Number(totals.unitsSold ?? 0))}
              changeLabel="net of returned units"
              color="purple"
            />
          </div>
        );
      }}
    />
  );
}