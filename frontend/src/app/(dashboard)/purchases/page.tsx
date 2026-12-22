'use client';
import { useLocale } from '@/i18n';
import React, { useState } from 'react';
import { useRouter } from 'next/navigation';
import { Plus, Eye, CheckCircle, PackageCheck, XCircle } from 'lucide-react';
import PageHeader from '@/components/ui/PageHeader';
import DataTable, { Column } from '@/components/ui/DataTable';
import Badge from '@/components/ui/Badge';
import Button from '@/components/ui/Button';
import Modal from '@/components/ui/Modal';
import ConfirmDialog from '@/components/ui/ConfirmDialog';
import ErrorState from '@/components/ui/ErrorState';
import { formatCurrency, formatDate } from '@/lib/utils';
import {
  useApprovePurchase,
  useCancelPurchase,
  usePurchases,
  useReceivePurchase,
} from '@/hooks/usePurchases';
import { useToast } from '@/components/ui/ToastProvider';
import type { PurchaseOrder } from '@/lib/api/purchasesApi';

const statusVariant: Record<string, 'success' | 'info' | 'default' | 'danger' | 'warning'> = {
  received: 'success', ordered: 'info', draft: 'default', cancelled: 'danger', rejected: 'danger',
  PAID: 'success', PENDING: 'info', CANCELLED: 'danger', REJECTED: 'danger', RECEIVED: 'success',
  ORDERED: 'info', DRAFT: 'default', PARTIALLY_RECEIVED: 'warning', RETURNED: 'warning',
};
const payVariant: Record<string, 'success' | 'warning' | 'danger'> = {
  paid: 'success', partial: 'warning', unpaid: 'danger',
  PAID: 'success', PARTIAL: 'warning', UNPAID: 'danger',
};

export default function PurchasesPage() {
  const { t } = useLocale();
  const router = useRouter();
  const { data: purchases = [], isLoading, error, refetch } = usePurchases();
  const approvePurchase = useApprovePurchase();
  const cancelPurchase = useCancelPurchase();
  const receivePurchase = useReceivePurchase();
  const { toast } = useToast();
  const [viewOrder, setViewOrder] = useState<PurchaseOrder | null>(null);
  const [cancelTarget, setCancelTarget] = useState<PurchaseOrder | null>(null);
  const [receiveTarget, setReceiveTarget] = useState<PurchaseOrder | null>(null);

  const confirmCancel = async () => {
    if (!cancelTarget) return;
    try {
      await cancelPurchase.mutateAsync({ id: cancelTarget.id });
      toast('success', 'Purchase order cancelled');
    } catch (error) {
      const message =
        (error as any)?.response?.data?.message ??
        (error as any)?.response?.data?.error ??
        (error as any)?.message ??
        'Unable to cancel this purchase order.';
      toast('error', 'Cancellation failed', String(message));
    } finally {
      setCancelTarget(null);
    }
  };

  const confirmReceive = async () => {
    if (!receiveTarget) return;
    try {
      await receivePurchase.mutateAsync(receiveTarget.id);
      toast('success', 'Goods received', `${receiveTarget.orderNumber} updated inventory.`);
    } catch (error) {
      const message =
        (error as any)?.response?.data?.message ??
        (error as any)?.response?.data?.error ??
        (error as any)?.message ??
        'Unable to receive this purchase order.';
      toast('error', 'Receiving failed', String(message));
    } finally {
      setReceiveTarget(null);
    }
  };

  const approveOrder = async (order: PurchaseOrder) => {
    try {
      await approvePurchase.mutateAsync({ id: order.id });
      toast('success', 'Purchase order approved', `${order.orderNumber} is ready for receiving.`);
    } catch (error) {
      const message =
        (error as any)?.response?.data?.message ??
        (error as any)?.response?.data?.error ??
        (error as any)?.message ??
        'Unable to approve this purchase order.';
      toast('error', 'Approval failed', String(message));
    }
  };

  const columns: Column<any>[] = [
    { key: 'orderNumber', label: t('common.reference'), render: (v, row) => <span className="font-mono text-xs font-semibold text-emerald-600">{String(v ?? row.reference ?? row.id)}</span> },
    { key: 'supplierName', label: t('finance.supplier') },
    { key: 'date', label: t('accounting.date'), render: v => formatDate(String(v || '')) },
    { key: 'totalAmount', label: t('POS.total'), render: (v, row) => <span className="font-semibold">{formatCurrency(Number(v ?? row.total ?? 0))}</span> },
    { key: 'paymentStatus', label: t('purchases.payment'), render: v => <Badge variant={payVariant[String(v)] ?? 'default'}>{String(v)}</Badge> },
    { key: 'status', label: t('common.status'), render: v => <Badge variant={statusVariant[String(v)] ?? 'default'}>{String(v)}</Badge> },
  ];

  if (error) return <ErrorState error={error} retry={refetch} />;

  return (
    <div>
      <PageHeader
        title={t('navigation.purchases')}
        subtitle={`${purchases.length} orders total`}
        actions={<Button onClick={() => router.push('/purchases/new')}><Plus size={16} /> {t('purchases.newPo')}</Button>}
      />
      <DataTable
        columns={columns} data={purchases} loading={isLoading} searchable
        searchPlaceholder="Search orders..."
        actions={row => (
          <div className="flex items-center justify-end gap-1">
            <button onClick={() => setViewOrder(row as unknown as PurchaseOrder)} aria-label={`View order ${(row as any).orderNumber ?? ''}`} className="p-1.5 rounded hover:bg-gray-100 dark:hover:bg-gray-700 text-gray-500 hover:text-emerald-600">
              <Eye size={15} />
            </button>
            {String((row as any).status).toUpperCase() === 'DRAFT' && (
              <Button size="sm" variant="outline" loading={approvePurchase.isPending} onClick={() => void approveOrder(row as PurchaseOrder)}>
                <CheckCircle size={14} /> {t('compliance.approve')} </Button>
            )}
            {['ORDERED', 'PARTIALLY_RECEIVED'].includes(String((row as any).status).toUpperCase()) && (
              <Button size="sm" variant="outline" onClick={() => setReceiveTarget(row as PurchaseOrder)}>
                <PackageCheck size={14} /> {t('purchases.receive')} </Button>
            )}
            {['DRAFT', 'ORDERED'].includes(String((row as any).status).toUpperCase()) && (
              <button onClick={() => setCancelTarget(row as PurchaseOrder)} aria-label={`Cancel order ${(row as any).orderNumber ?? ''}`} className="p-1.5 rounded hover:bg-gray-100 dark:hover:bg-gray-700 text-gray-500 hover:text-red-600">
                <XCircle size={15} />
              </button>
            )}
          </div>
        )}
      />

      <Modal open={!!viewOrder} onClose={() => setViewOrder(null)} title={`Purchase Order — ${viewOrder?.reference}`} size="xl">
        {viewOrder && (
          <div className="space-y-4">
            <div className="grid grid-cols-2 gap-4 text-sm">
              <div><p className="text-gray-500">{t('finance.supplier')}</p><p className="font-medium">{viewOrder.supplierName}</p></div>
              <div><p className="text-gray-500">{t('accounting.date')}</p><p className="font-medium">{formatDate(viewOrder.date || '')}</p></div>
              <div><p className="text-gray-500">{t('common.status')}</p><Badge variant={statusVariant[viewOrder.status] ?? 'default'}>{viewOrder.status}</Badge></div>
              <div><p className="text-gray-500">{t('purchases.payment')}</p><Badge variant={payVariant[viewOrder.paymentStatus || ''] ?? 'default'}>{viewOrder.paymentStatus}</Badge></div>
            </div>
            <table className="w-full text-sm border rounded-lg overflow-hidden">
              <thead className="bg-gray-50 dark:bg-gray-700">
                <tr>{['Product', 'Qty', 'Unit Cost', 'Total'].map((h: any) => <th key={h} className="px-3 py-2 text-left text-xs font-semibold text-gray-500">{h}</th>)}</tr>
              </thead>
              <tbody>{(viewOrder.items ?? []).map((item: any, i: number) => (
                // Guarded: a purchase order with no lines is a valid record, and
                // the backend omits `items` entirely in that case. Without the
                // guard, opening such an order threw a TypeError that replaced
                // the whole dashboard segment with the error boundary.
                <tr key={i} className="border-t">
                  <td className="px-3 py-2">{item.productName}</td>
                  <td className="px-3 py-2">{item.quantity}</td>
                  <td className="px-3 py-2">{formatCurrency(item.unitCost || 0)}</td>
                  <td className="px-3 py-2 font-semibold">{formatCurrency(item.total || 0)}</td>
                </tr>
              ))}</tbody>
            </table>
            <div className="flex justify-end gap-6 text-sm border-t pt-3">
              <span className="text-gray-900 dark:text-gray-100 font-bold text-base">{t('purchases.total')} {formatCurrency(viewOrder.total || 0)}</span>
            </div>
          </div>
        )}
      </Modal>
      <ConfirmDialog open={!!cancelTarget} onClose={() => setCancelTarget(null)} onConfirm={confirmCancel} title={t('purchases.cancelPurchaseOrder')} message={`Cancel ${cancelTarget?.orderNumber ?? cancelTarget?.reference}? This cannot be undone.`} confirmLabel="Cancel order" loading={cancelPurchase.isPending} />
      <ConfirmDialog open={!!receiveTarget} onClose={() => setReceiveTarget(null)} onConfirm={confirmReceive} title={t('purchases.receivePurchaseOrder')} message={`Receive the remaining goods on ${receiveTarget?.orderNumber}? This updates inventory and accounting.`} confirmLabel="Receive goods" loading={receivePurchase.isPending} />
    </div>
  );
}
