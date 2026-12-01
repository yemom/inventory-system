'use client';
import React, { useState } from 'react';
import { useRouter } from 'next/navigation';
import { Plus, Eye, ExternalLink } from 'lucide-react';
import PageHeader from '@/components/ui/PageHeader';
import DataTable, { Column } from '@/components/ui/DataTable';
import Badge from '@/components/ui/Badge';
import Button from '@/components/ui/Button';
import Modal from '@/components/ui/Modal';
import ConfirmDialog from '@/components/ui/ConfirmDialog';
import ErrorState from '@/components/ui/ErrorState';
import ErrorBoundary from '@/components/ui/ErrorBoundary';
import { formatCurrency, formatDate } from '@/lib/utils';
import { useSales, useDeleteSale } from '@/hooks/useSales';
import { useToast } from '@/components/ui/ToastProvider';
import type { SaleOrder } from '@/lib/api/salesApi';

const statusVariant: Record<string, 'success' | 'info' | 'default' | 'danger'> = {
  delivered: 'success', confirmed: 'info', draft: 'default', cancelled: 'danger',
  PAID: 'success', PENDING: 'info', CANCELLED: 'danger',
};
/**
 * Placeholder for a value the record does not carry.
 *
 * A visible dash rather than an empty cell: an empty cell is indistinguishable
 * from a rendering bug, so a reader cannot tell "nobody was recorded" from "the
 * column is broken".
 */
const Dash = () => <span className="text-gray-400 dark:text-gray-500">—</span>;

const payVariant: Record<string, 'success' | 'warning' | 'danger'> = {
  paid: 'success', partial: 'warning', unpaid: 'danger',
  PAID: 'success', PARTIAL: 'warning', UNPAID: 'danger',
};

export default function SalesPage() {
  const router = useRouter();
  const { data: sales = [], isLoading, error, refetch } = useSales();
  const { toast } = useToast();
  const [viewOrder, setViewOrder] = useState<SaleOrder | null>(null);

  /*
   * There is deliberately no "delete order" here.
   *
   * The list previously offered one, and it could never work: the API has no
   * DELETE on a sale, so every press returned 405 Method Not Allowed. Beyond
   * being a control that does nothing, deleting a recorded sale is the wrong
   * operation for an accounting system — it would erase the audit trail and
   * leave the stock movements it posted behind with nothing referencing them.
   * A sale is reversed through void-request/void-approve or a refund, both of
   * which record who did it and why.
   */

  const rows = React.useMemo(
    () =>
      (sales as any[]).map((s) => ({
        ...s,
        reference: s.reference ?? s.orderNumber ?? s.id,
        total: Number(s.finalAmount ?? s.total ?? s.totalAmount ?? 0),
        paid:
          s.paid ??
          (String(s.paymentStatus ?? s.status ?? '').toUpperCase() === 'PAID'
            ? Number(s.finalAmount ?? s.total ?? s.totalAmount ?? 0)
            : 0),
      })),
    [sales],
  );

  const columns: Column<any>[] = [
    { key: 'reference', label: 'Reference', render: v => <span className="font-mono text-xs font-semibold text-blue-600">{String(v)}</span> },
    { key: 'customerName', label: 'Customer', render: v => v ? String(v) : <Dash /> },
    {
      key: 'cashier',
      label: 'Cashier',
      // Rendered from the reference the API already sent. An order with no
      // recorded creator (imported, seeded, or created before the field
      // existed) shows a dash rather than a blank cell that reads as a bug.
      render: (_v, row) => {
        const name = row?.cashier?.name;
        return name ? <span className="text-sm">{name}</span> : <Dash />;
      },
    },
    {
      key: 'branch',
      label: 'Branch',
      render: (_v, row) => {
        // Prefer the branch recorded on the cashier: it is the shop. Fall back
        // to the warehouse stock actually left, which every sale that moved
        // goods has — a blank cell otherwise reads as missing data when it is
        // simply recorded under a different name.
        const name = row?.branch?.name ?? row?.warehouseName;
        return name ? <span className="text-sm">{name}</span> : <Dash />;
      },
    },
    { key: 'date', label: 'Date', render: v => formatDate(String(v || '')) },
    { key: 'total', label: 'Total', render: v => <span className="font-semibold">{formatCurrency(Number(v))}</span> },
    { key: 'paid', label: 'Paid', render: v => formatCurrency(Number(v)) },
    { key: 'paymentStatus', label: 'Payment', render: v => <Badge variant={payVariant[String(v)] ?? 'default'}>{String(v)}</Badge> },
    { key: 'status', label: 'Status', render: v => <Badge variant={statusVariant[String(v)] ?? 'default'}>{String(v)}</Badge> },
  ];

  if (error) return <ErrorState error={error} retry={refetch} />;

  return (
    <ErrorBoundary label="Sales">
    <div>
      <PageHeader
        title="Sales"
        subtitle={`${rows.length} orders total`}
        actions={
          <Button onClick={() => router.push('/sales/new')}>
            <Plus size={16} /> New Sale
          </Button>
        }
      />
      <DataTable
        columns={columns} data={rows} loading={isLoading} searchable
        searchPlaceholder="Search orders..."
        actions={row => (
          <div className="flex items-center justify-end gap-1">
            {/* Icon-only buttons need an accessible name; without one a screen
                reader announces a bare button and the action is undiscoverable. */}
            <button
              type="button"
              title="View order"
              aria-label={`View order ${row.reference}`}
              onClick={() => setViewOrder(row as unknown as SaleOrder)}
              className="p-1.5 rounded hover:bg-gray-100 dark:hover:bg-gray-700 text-gray-500 hover:text-blue-600"
            >
              <Eye size={15} />
            </button>
            <button
              type="button"
              title="Open order page"
              aria-label={`Open order ${row.reference}`}
              onClick={() => router.push(`/sales/${row.id}`)}
              className="p-1.5 rounded hover:bg-gray-100 dark:hover:bg-gray-700 text-gray-500 hover:text-blue-600"
            >
              <ExternalLink size={15} />
            </button>
            </div>
        )}
      />

      {/* Order Detail Modal */}
      <Modal open={!!viewOrder} onClose={() => setViewOrder(null)} title={`Order — ${viewOrder?.reference}`} size="xl">
        {viewOrder && (
          <div className="space-y-4">
            <div className="grid grid-cols-2 gap-4 text-sm">
              <div><p className="text-gray-500">Customer</p><p className="font-medium">{viewOrder.customerName ?? '—'}</p></div>
              <div><p className="text-gray-500">Date</p><p className="font-medium">{formatDate(viewOrder.date || '')}</p></div>
              <div>
                <p className="text-gray-500">Cashier</p>
                <p className="font-medium">{viewOrder.cashier?.name ?? '—'}</p>
              </div>
              <div>
                <p className="text-gray-500">Branch</p>
                <p className="font-medium">{viewOrder.branchName ?? viewOrder.branch?.name ?? '—'}</p>
              </div>
              <div>
                <p className="text-gray-500">Warehouse</p>
                <p className="font-medium">{viewOrder.warehouseName ?? '—'}</p>
              </div>
              <div><p className="text-gray-500">Status</p><Badge variant={statusVariant[viewOrder.status ?? ''] ?? 'default'}>{viewOrder.status}</Badge></div>
              <div><p className="text-gray-500">Payment</p><Badge variant={payVariant[viewOrder.paymentStatus || ''] ?? 'default'}>{viewOrder.paymentStatus}</Badge></div>
            </div>
            <table className="w-full text-sm border rounded-lg overflow-hidden">
              <thead className="bg-gray-50 dark:bg-gray-700">
                <tr>{['Product', 'Qty', 'Unit Price', 'Discount', 'Total'].map((h: any) => <th key={h} className="px-3 py-2 text-left text-xs font-semibold text-gray-500">{h}</th>)}</tr>
              </thead>
              {/* Guarded: an order with no lines is a valid record, and the
                  backend omits `items` entirely in that case. `viewOrder.items.map`
                  threw and took the whole page down with it. */}
              <tbody>{(viewOrder.items ?? []).map((item, i) => (
                <tr key={i} className="border-t">
                  <td className="px-3 py-2">{item.productName ?? '—'}</td>
                  <td className="px-3 py-2">{item.quantity}</td>
                  <td className="px-3 py-2">{formatCurrency(item.unitPrice ?? 0)}</td>
                  <td className="px-3 py-2">{formatCurrency(item.discount ?? 0)}</td>
                  <td className="px-3 py-2 font-semibold">{formatCurrency(item.total || 0)}</td>
                </tr>
              ))}</tbody>
            </table>
            <div className="flex justify-end gap-6 text-sm border-t pt-3">
              {/* `totalAmount` is the pre-discount subtotal; there is no
                  `subtotal` field, so reading one rendered ETB 0.00 on every
                  order. Typing the response caught it. */}
              <span className="text-gray-500">Subtotal: <strong>{formatCurrency(viewOrder.totalAmount ?? 0)}</strong></span>
              <span className="text-gray-500">Discount: <strong>{formatCurrency(viewOrder.discount || 0)}</strong></span>
              <span className="text-gray-900 dark:text-gray-100 font-bold text-base">Total: {formatCurrency(viewOrder.total || 0)}</span>
            </div>
          </div>
        )}
      </Modal>

      </div>
    </ErrorBoundary>
  );
}
