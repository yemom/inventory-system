'use client';
import { useLocale } from '@/i18n';

import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { AlertTriangle, Package, TrendingUp, Warehouse } from 'lucide-react';
import PageHeader from '@/components/ui/PageHeader';
import StatCard from '@/components/ui/StatCard';
import { Card, CardContent } from '@/components/ui/Card';
import ReportScreen from '@/components/reports/ReportScreen';
import { reportsApi } from '@/lib/api/aiApi';
import { formatCurrency } from '@/lib/utils';

/**
 * Stock: where it is, how it got there, and what went missing.
 *
 * <h2>What changed and why it mattered</h2>
 *
 * <p>The category summary this screen used to show was built in the browser by
 * multiplying each product's quantity by its {@code purchasePrice}. That is the
 * product's <em>current</em> purchase price, so the valuation moved whenever a
 * price was edited, and it ignored the fact that stock sits in several
 * warehouses at different average costs. It also could not say where any of the
 * stock was.
 *
 * <p>Everything on this screen now reads from the reports service, which values
 * stock at the moving weighted average actually held per warehouse and keeps the
 * movement ledger as the record of how it got there. Four views:
 * movements, transfers, shrinkage and slow-moving stock.
 */

type View = 'movements' | 'transfers' | 'shrinkage' | 'slow-moving';

const VIEWS: Array<{ key: View; labelKey: string; noteKey: string }> = [
  {
    key: 'movements',
    labelKey: 'inventory.movementHistory',
    noteKey: 'inventory.movementHistoryNote',
  },
  {
    key: 'transfers',
    labelKey: 'inventory.warehouseTransfers',
    noteKey: 'inventory.warehouseTransfersNote',
  },
  {
    key: 'shrinkage',
    labelKey: 'inventory.adjustmentsAndLosses',
    noteKey: 'inventory.adjustmentsAndLossesNote',
  },
  {
    key: 'slow-moving',
    labelKey: 'inventory.slowMoving',
    noteKey: 'inventory.slowMovingNote',
  },
];

export default function InventoryReportPage() {
  const { t, formatNumber } = useLocale();
  const [view, setView] = useState<View>('movements');

  // The portfolio summary is taken from the valuation report rather than
  // recomputed here, so the number on this page and the number on the valuation
  // report are the same number.
  const { data: valuation } = useQuery({
    queryKey: ['report', 'inventory-valuation'],
    queryFn: () => reportsApi.get('inventory-valuation', {}),
    retry: false,
  });

  const rows: any[] = valuation?.rows ?? [];
  const retail = rows.reduce((sum, r) => sum + Number(r.valueAtRetail ?? 0), 0);
  const cost = Number(valuation?.totals?.totalValueAtCost ?? 0);
  const units = Number(valuation?.totals?.totalUnits ?? 0);

  // Reorder levels are not part of a valuation — it answers "what is this
  // worth", not "is this enough" — so the low-stock figure is read from the
  // report that does compare quantity to each product's reorder level. Reading
  // it off a valuation row could only ever compare against `undefined`, which
  // silently reduced "low or out of stock" to "quantity is zero".
  const { data: stock } = useQuery({
    queryKey: ['report', 'inventory-low-stock'],
    queryFn: () => reportsApi.get('inventory', {}),
    retry: false,
  });
  const needsReordering = stock
    ? Number(stock.lowStockCount ?? 0) + Number(stock.outOfStockCount ?? 0)
    : null;

  // Grouped by the warehouse the stock actually sits in. This keyed on the first
  // word of the product *name*, so a panel headed "Where the value sits — stock
  // is valued per warehouse" was really ranking products called "Coffee…",
  // "Tea…" and "Sugar…" by value.
  const byWarehouse = rows.reduce<Record<string, { units: number; cost: number }>>(
    (acc, row) => {
      const key = String(row.warehouse ?? 'Unassigned');
      acc[key] ??= { units: 0, cost: 0 };
      acc[key].units += Number(row.quantity ?? 0);
      acc[key].cost += Number(row.valueAtCost ?? 0);
      return acc;
    },
    {},
  );

  const active = VIEWS.find((v) => v.key === view)!;

  return (
    <div className="space-y-6">
      <PageHeader
        title={t('navigation.inventory')}
        subtitle={t('inventory.whereStockIsHowIt')}
      />

      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <StatCard
          title={t('inventory.stockAtCost')}
          value={valuation ? formatCurrency(cost) : '…'}
          changeLabel={t('inventory.movingWeightedAverage')}
          color="blue"
          icon={<Warehouse size={20} />}
        />
        <StatCard
          title={t('inventory.unitsOnHand')}
          value={valuation ? formatNumber(units) : '…'}
          changeLabel={t('inventory.productWarehouseLines', { count: formatNumber(rows.length) })}
          color="purple"
          icon={<Package size={20} />}
        />
        <StatCard
          title={t('inventory.unrealisedMargin')}
          value={valuation ? formatCurrency(retail - cost) : '…'}
          changeLabel={t('inventory.ifEverythingSoldAtList')}
          color="emerald"
          icon={<TrendingUp size={20} />}
        />
        <StatCard
          title={t('inventory.lowOrOutOfStock')}
          value={needsReordering === null ? '…' : formatNumber(needsReordering)}
          changeLabel={t('inventory.productsAtOrBelowReorder')}
          color="red"
          icon={<AlertTriangle size={20} />}
        />
      </div>

      {/* ── Portfolio by warehouse line count ──────────────────────────── */}
      <Card>
        <CardContent className="p-0">
          <div className="px-4 py-3 border-b border-gray-200 dark:border-gray-700">
            <h3 className="text-sm font-bold text-gray-900 dark:text-gray-100">
              {t('inventory.whereTheValueSits')} </h3>
            <p className="text-xs text-gray-500">
              {t('inventory.stockIsValuedPerWarehouse')} </p>
          </div>
          <div className="px-4 py-3">
            {Object.keys(byWarehouse).length === 0 ? (
              <p className="py-4 text-center text-xs text-gray-500">
                {t('inventory.nothingIsCurrentlyHeldIn')} </p>
            ) : (
              <dl className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-5 gap-x-6 gap-y-2 text-sm">
                {Object.entries(byWarehouse)
                  .sort((a, b) => b[1].cost - a[1].cost)
                  .slice(0, 10)
                  .map(([key, stats]) => (
                    <div key={key} className="min-w-0">
                      <dt className="text-xs text-gray-500 truncate">{key}</dt>
                      <dd className="tabular-nums text-gray-800 dark:text-gray-200">
                        {formatCurrency(stats.cost)}
                      </dd>
                      <dd className="text-[11px] text-gray-500">
                        {formatNumber(stats.units)} {t('inventory.units')} </dd>
                    </div>
                  ))}
              </dl>
            )}
          </div>
        </CardContent>
      </Card>

      {/* ── Views ───────────────────────────────────────────────────────── */}
      <div className="flex flex-wrap items-center gap-1 border-b border-gray-200 dark:border-gray-700">
        {VIEWS.map((item) => (
          <button
            key={item.key}
            type="button"
            onClick={() => setView(item.key)}
            aria-pressed={view === item.key}
            className={`px-3 py-2 text-sm font-medium border-b-2 -mb-px transition-colors ${
              view === item.key
                ? 'border-blue-600 text-blue-600 dark:text-blue-400'
                : 'border-transparent text-gray-500 dark:text-gray-500 hover:text-gray-700 dark:hover:text-gray-300'
            }`}
          >
            {t(item.labelKey)}
          </button>
        ))}
      </div>

      <p className="text-xs text-gray-500">{t(active.noteKey)}</p>

      {view === 'movements' && (
        <ReportScreen
          title={t('inventory.movementHistory')}
          hideHeader
          report="movements"
          columns={[
            { key: 'date', label: t('accounting.date') },
            { key: 'type', label: t('accounting.type') },
            { key: 'product', label: t('CRM.product') },
            { key: 'from', label: t('humanResources.from') },
            { key: 'to', label: t('humanResources.to') },
            { key: 'quantity', label: t('common.quantity'), numeric: true },
            { key: 'unitCost', label: t('inventory.unitCost2'), money: true },
            { key: 'reference', label: t('common.reference') },
            { key: 'reason', label: t('accounting.reason') },
            { key: 'recordedBy', label: t('inventory.recordedBy') },
          ]}
        />
      )}

      {view === 'transfers' && (
        <ReportScreen
          title={t('inventory.warehouseTransfers')}
          hideHeader
          report="transfers"
          columns={[
            { key: 'date', label: t('accounting.date') },
            { key: 'product', label: t('CRM.product') },
            { key: 'from', label: t('humanResources.from') },
            { key: 'to', label: t('humanResources.to') },
            { key: 'quantity', label: t('common.quantity'), numeric: true },
            { key: 'reference', label: t('common.reference') },
            { key: 'recordedBy', label: t('inventory.recordedBy') },
          ]}
        />
      )}

      {view === 'shrinkage' && (
        <ReportScreen
          title={t('inventory.adjustmentsDamageExpiry')}
          hideHeader
          report="shrinkage"
          columns={[
            { key: 'date', label: t('accounting.date') },
            { key: 'type', label: t('accounting.type') },
            { key: 'product', label: t('CRM.product') },
            { key: 'warehouse', label: t('inventory.warehouse') },
            { key: 'quantity', label: t('inventory.unitsLost'), numeric: true },
            { key: 'unitCost', label: t('inventory.unitCost2'), money: true },
            { key: 'value', label: t('inventory.valueLost'), money: true },
            { key: 'reason', label: t('accounting.reason') },
            { key: 'approvedBy', label: t('inventory.approvedBy') },
            { key: 'reference', label: t('common.reference') },
          ]}
        />
      )}

      {view === 'slow-moving' && (
        <ReportScreen
          title={t('inventory.slowMovingStock')}
          hideHeader
          report="slow-moving"
          dateFiltered={false}
          extraParams={{ lookbackDays: 60 }}
          columns={[
            { key: 'sku', label: 'SKU' },
            { key: 'product', label: t('CRM.product') },
            { key: 'quantity', label: t('inventory.onHand'), numeric: true },
            { key: 'unitCost', label: t('inventory.unitCost2'), money: true },
            { key: 'valueAtCost', label: t('inventory.valueAtCost'), money: true },
            { key: 'reorderLevel', label: t('inventory.reorderLevel') },
          ]}
        />
      )}
    </div>
  );
}