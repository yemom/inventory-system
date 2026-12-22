'use client';
import { useLocale } from '@/i18n';

import React from 'react';
import ReportScreen from '@/components/reports/ReportScreen';
import StatCard from '@/components/ui/StatCard';
import { useWarehouses } from '@/hooks/useWarehouses';
import { formatCurrency } from '@/lib/utils';

/**
 * What the stock on hand is worth.
 *
 * <p>Valued at a moving weighted average, recalculated every time goods are
 * received: the average cost of everything held, not today's purchase price and
 * not the price the oldest batch was bought at. The method is named on the
 * screen rather than left implicit, because "what is this worth" has more than
 * one defensible answer and a reader is entitled to know which one is being
 * given.
 *
 * <p>Value at retail and potential margin are shown alongside, clearly labelled
 * as what <em>would</em> be realised if everything sold at list. It is not
 * money, and it is not in the financial reports.
 */
export default function InventoryValuePage() {
  const { t, formatNumber } = useLocale();
  const { data: warehouses = [] } = useWarehouses();
  const [warehouseId, setWarehouseId] = React.useState('');

  const filter = warehouseId
    ? (
        <label className="flex items-center gap-2 text-xs text-gray-500">
          {t('inventory.warehouse')} <select
            value={warehouseId}
            onChange={(event) => setWarehouseId(event.target.value)}
            className="rounded-md border border-gray-200 dark:border-gray-600 bg-white dark:bg-gray-800 px-2 py-1 text-xs"
          >
            <option value="">{t('inventory.allWarehouses')}</option>
            {(warehouses as any[]).map((w) => (
              <option key={w.id} value={String(w.id)}>
                {w.name ?? `Warehouse ${w.id}`}
              </option>
            ))}
          </select>
        </label>
      )
    : null;

  return (
    <ReportScreen
      title={t('inventory.inventoryValuation')}
      subtitle={t('inventory.stockOnHandAtMoving')}
      report="inventory-valuation"
      dateFiltered={false}
      extraParams={warehouseId ? { warehouseId } : {}}
      filters={filter}
      columns={[
        { key: 'sku', label: 'SKU' },
        { key: 'product', label: t('CRM.product') },
        { key: 'warehouse', label: t('inventory.warehouse') },
        { key: 'quantity', label: t('inventory.onHand'), numeric: true },
        { key: 'unitCost', label: t('inventory.unitCost2'), money: true },
        { key: 'valueAtCost', label: t('inventory.valueAtCost'), money: true },
        { key: 'unitPrice', label: t('inventory.listPrice'), money: true },
        { key: 'valueAtRetail', label: t('inventory.valueAtRetail'), money: true },
        { key: 'potentialMargin', label: t('inventory.potentialMargin'), money: true },
      ]}
      summary={(payload) => {
        const rows: any[] = payload.rows ?? [];
        const retail = rows.reduce(
          (sum, r) => sum + Number(r.valueAtRetail ?? 0),
          0,
        );
        const cost = Number(payload.totals?.totalValueAtCost ?? 0);
        const units = Number(payload.totals?.totalUnits ?? 0);
        return (
          <div className="space-y-4">
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
              <StatCard
                title={t('inventory.stockAtCost')}
                value={formatCurrency(cost)}
                changeLabel="what the business paid"
                color="blue"
              />
              <StatCard
                title={t('inventory.unitsOnHand')}
                value={formatNumber(units)}
                changeLabel={`${rows.length} product/warehouse lines`}
                color="purple"
              />
              <StatCard
                title={t('inventory.valueAtRetail2')}
                value={formatCurrency(retail)}
                changeLabel="if everything sold at list"
                color="emerald"
              />
              <StatCard
                title={t('inventory.grossMarginOnHand')}
                value={retail > 0 ? `${(((retail - cost) / retail) * 100).toFixed(1)}%` : '—'}
                changeLabel="not yet realised"
                color="amber"
              />
            </div>
            {payload.method && (
              <p className="text-xs text-gray-500">
                {t('inventory.costingMethod')} {String(payload.method)}.
              </p>
            )}
          </div>
        );
      }}
    />
  );
}