'use client';
import { useLocale } from '@/i18n';
import React from 'react';
import { Warehouse, AlertTriangle, Package, ArrowUpDown } from 'lucide-react';
import PageHeader from '@/components/ui/PageHeader';
import DataTable, { Column } from '@/components/ui/DataTable';
import Badge from '@/components/ui/Badge';
import { Card, CardContent, CardHeader } from '@/components/ui/Card';
import StatCard from '@/components/ui/StatCard';
import ErrorState from '@/components/ui/ErrorState';
import { useInventory } from '@/hooks/useInventory';
import type { Product } from '@/lib/api/productsApi';
import { formatCurrency } from '@/lib/utils';
import { StatCardSkeleton } from '@/components/ui/Skeleton';

export default function InventoryPage() {
  const { t } = useLocale();
  const { data: products = [], isLoading, error, refetch } = useInventory();

  const totalValue = products.reduce((s, p) => s + (p.quantity ?? 0) * (p.purchasePrice ?? 0), 0);
  const lowStock = products.filter(p => p.quantity > 0 && p.reorderLevel && p.quantity <= p.reorderLevel).length;
  const outOfStock = products.filter(p => p.quantity === 0).length;
  const totalSKUs = products.filter((p: any) => p.active).length;

  const columns: Column<any>[] = [
    { key: 'name', label: t('CRM.product'), render: (_, row) => (
      <div>
        <p className="font-medium text-gray-900 dark:text-gray-100">{String(row.name)}</p>
        <p className="text-xs text-gray-500 font-mono">{String(row.sku)}</p>
      </div>
    )},
    { key: 'categoryName', label: t('products.category') },
    { key: 'quantity', label: t('products.qtyOnHand'), render: (v, row) => {
      const qty = Number(v); const rl = Number(row.reorderLevel);
      const reserved = Number(row.reservedQuantity ?? 0);
      const available = Number(row.availableQuantity ?? qty);
      return (
        <div>
          <span className={qty === 0 ? 'text-red-600 font-bold' : qty <= rl ? 'text-amber-600 font-semibold' : 'text-emerald-600 font-semibold'}>
            {qty} {String(row.unit)}
          </span>
          {reserved > 0 && (
            <p className="text-[11px] text-amber-600 dark:text-amber-400">
              {reserved} {t('inventory.reserved')} {available} {t('inventory.available')} </p>
          )}
        </div>
      );
    }},
    { key: 'reorderLevel', label: t('inventory.reorderAt'), render: (v, row) => `${v} ${row.unit}` },
    { key: 'purchasePrice', label: t('inventory.unitCost'), render: v => formatCurrency(Number(v)) },
    { key: 'stockValue', label: t('inventory.stockValue'), render: (_, row) => formatCurrency(Number(row.quantity) * Number(row.purchasePrice)) },
    { key: 'status', label: t('common.status'), render: (_, row) => {
      const qty = Number(row.quantity); const rl = Number(row.reorderLevel);
      if (qty === 0) return <Badge variant="danger">{t('products.outOfStock')}</Badge>;
      if (qty <= rl) return <Badge variant="warning">{t('products.lowStock')}</Badge>;
      return <Badge variant="success">{t('inventory.inStock')}</Badge>;
    }},
  ];

  if (error) return <ErrorState error={error} retry={refetch} />;

  return (
    <div className="space-y-6">
      <PageHeader title={t('navigation.inventory')} subtitle={t('inventory.realTimeStockLevelsAnd')} />

      <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
        {isLoading ? Array.from({ length: 4 }).map((_, i) => <StatCardSkeleton key={i} />) : (
          <>
            <StatCard title={t('inventory.totalSkus')} value={totalSKUs} icon={<Package size={22} />} color="blue" />
            <StatCard title={t('inventory.stockValue')} value={formatCurrency(totalValue)} icon={<Warehouse size={22} />} color="emerald" />
            <StatCard title={t('inventory.lowStockItems')} value={lowStock} icon={<AlertTriangle size={22} />} color="amber" />
            <StatCard title={t('products.outOfStock')} value={outOfStock} icon={<Package size={22} />} color="red" />
          </>
        )}
      </div>

      <Card>
        <CardHeader>
          <h3 className="font-semibold text-gray-800 dark:text-gray-200">{t('navigation.stockOverview')}</h3>
        </CardHeader>
        <CardContent className="p-0 pb-4">
          <DataTable
            columns={columns}
            data={products}
            loading={isLoading}
            searchable
            searchPlaceholder="Search products..."
          />
        </CardContent>
      </Card>
    </div>
  );
}
