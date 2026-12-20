'use client';
import { useLocale } from '@/i18n';

import React, { useMemo, useState } from 'react';

import { useQuery } from '@tanstack/react-query';
import { AlertTriangle, CalendarClock, Wallet } from 'lucide-react';

import PageHeader from '@/components/ui/PageHeader';
import DataTable, { Column } from '@/components/ui/DataTable';
import Button from '@/components/ui/Button';
import StatCard from '@/components/ui/StatCard';
import Modal from '@/components/ui/Modal';
import Input from '@/components/ui/Input';
import Select from '@/components/ui/Select';
import ErrorState from '@/components/ui/ErrorState';
import { Card, CardContent } from '@/components/ui/Card';

import { formatCurrency, formatDate } from '@/lib/utils';
import { reportsApi } from '@/lib/api/aiApi';
import { useCreateSupplierPayment } from '@/hooks/useFinance';
import { useToast } from '@/components/ui/ToastProvider';

/**
 * What the business owes its suppliers.
 *
 * <h2>What changed and why it mattered</h2>
 *
 * <p>The balances used to be derived in the browser from the purchases list,
 * subtracting a field named {@code paid} that the list endpoint no longer
 * returned — so every purchase looked unpaid, and the page reported the full
 * order value as a liability. It also counted orders that had been placed but
 * not received, which is not a payable: the supplier has not delivered and the
 * business has nothing to owe for yet.
 *
 * <p>Both are now decided on the server. {@code /reports/payables} walks every
 * order with a balance regardless of pagination, uses the amount actually paid,
 * and includes only goods that have been received. The distinction is stated on
 * the page because it is the one most often got wrong: an order in transit is
 * neither stock nor a payable.
 */

/** One row of the payables report. */
interface PayableRow {
  supplier: string;
  orderCount: number;
  orderTotal: number;
  paid: number;
  outstanding: number;
  oldestDueDate: string;
  overdue: boolean;
  orders: string[];
}

interface PayableOrder {
  id: number;
  orderNumber: string;
  supplier: string;
  status: string;
  orderTotal: number;
  paid: number;
  outstanding: number;
  dueDate?: string | null;
  overdue: boolean;
}

/**
 * A starting reference for a supplier payment.
 *
 * <p>Only a suggestion — the field is editable, and the operator's own bank
 * reference is what should end up in the ledger.
 */
function suggestedReference(prefix: string): string {
  return `${prefix}-${Date.now().toString().slice(-8)}`;
}

export default function PayablesPage() {
  const { t } = useLocale();
  const { toast } = useToast();
  const [asOf, setAsOf] = useState(() => new Date().toISOString().slice(0, 10));

  const { data, isLoading, error, refetch } = useQuery({
    queryKey: ['report', 'payables', asOf],
    queryFn: () => reportsApi.get('payables', { asOf }),
    retry: false,
  });

  const createPayment = useCreateSupplierPayment();

  const [open, setOpen] = useState(false);
  const [selectedRow, setSelectedRow] = useState<PayableRow | null>(null);
  const [selectedOrderId, setSelectedOrderId] = useState('');
  const [amount, setAmount] = useState('');
  const [method, setMethod] = useState('BANK');
  const [reference, setReference] = useState('');

  const rows: PayableRow[] = data?.rows ?? [];
  const payableOrders: PayableOrder[] = data?.purchaseOrders ?? [];
  const totals = data?.totals ?? {};

  const openOrders = useMemo(() => {
    if (!selectedRow) return [];
    const needle = selectedRow.supplier.trim().toLowerCase();
    return payableOrders
      .filter((order) => order.supplier.trim().toLowerCase() === needle)
      .map((order) => ({
        id: String(order.id),
        label: `${order.orderNumber} — ${formatCurrency(order.outstanding)} outstanding`,
      }));
  }, [selectedRow, payableOrders]);

  const outstandingOnOrder = useMemo(() => {
    const order = payableOrders.find(
      (item) => String(item.id) === selectedOrderId,
    );
    return order?.outstanding ?? 0;
  }, [payableOrders, selectedOrderId]);

  const startPayment = (row: PayableRow, orderId?: number) => {
    setSelectedRow(row);
    setSelectedOrderId(orderId == null ? '' : String(orderId));
    const order = payableOrders.find((item) => item.id === orderId);
    setAmount(order ? String(order.outstanding) : '');
    setReference(suggestedReference('PAY'));
    setMethod('BANK');
    setOpen(true);
  };

  const close = () => {
    if (createPayment.isPending) return;
    setOpen(false);
    setSelectedRow(null);
    setSelectedOrderId('');
  };

  const submit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!selectedRow) return;

    const value = Number.parseFloat(amount);
    if (!Number.isFinite(value) || value <= 0) {
      toast('warning', 'Invalid amount', 'Enter an amount greater than zero.');
      return;
    }
    if (!selectedOrderId) {
      toast(
        'warning',
        'Choose an order',
        'A payment must be recorded against a specific purchase order.',
      );
      return;
    }
    if (value > outstandingOnOrder + 0.01) {
      toast(
        'warning',
        'Amount too large',
        `That order has ${formatCurrency(outstandingOnOrder)} outstanding.`,
      );
      return;
    }
    if (!reference.trim()) {
      toast('warning', 'Reference required', 'Enter a transaction reference.');
      return;
    }

    try {
      await createPayment.mutateAsync({
        purchaseOrderId: selectedOrderId,
        amount: value,
        method,
        reference: reference.trim(),
        notes: `Payment to ${selectedRow.supplier}`,
      });
      toast(
        'success',
        'Payment recorded',
        `${formatCurrency(value)} paid to ${selectedRow.supplier}.`,
      );
      close();
      await refetch();
    } catch (err: unknown) {
      const message =
        (err as any)?.response?.data?.message ??
        (err as any)?.response?.data?.error ??
        (err as any)?.message ??
        'Failed to record the payment.';
      toast('error', 'Payment failed', message);
    }
  };

  const columns: Column<PayableRow>[] = [
    {
      key: 'supplier',
      label: t('finance.supplier'),
      render: (_, row) => (
        <div>
          <span className="font-semibold text-gray-900 dark:text-gray-100">
            {row.supplier}
          </span>
          <span className="block text-[11px] text-gray-500">
            {row.orders?.slice(0, 2).join(' · ')}
            {(row.orders?.length ?? 0) > 2
              ? ` · +${(row.orders?.length ?? 0) - 2} more`
              : ''}
          </span>
        </div>
      ),
    },
    {
      key: 'orderCount',
      label: t('finance.orders'),
      render: (v) => Number(v ?? 0).toString(),
    },
    {
      key: 'orderTotal',
      label: t('finance.ordered'),
      render: (v) => formatCurrency(Number(v ?? 0)),
    },
    { key: 'paid', label: t('common.paid'), render: (v) => formatCurrency(Number(v ?? 0)) },
    {
      key: 'outstanding',
      label: t('finance.owed'),
      render: (_, row) => (
        <span className="font-bold text-red-600 dark:text-red-400">
          {formatCurrency(row.outstanding)}
        </span>
      ),
    },
    {
      key: 'oldestDueDate',
      label: t('finance.due'),
      render: (v, row) =>
        row.overdue ? (
          <span className="text-red-600 dark:text-red-400">
            {formatDate(String(v))}
          </span>
        ) : (
          formatDate(String(v))
        ),
    },
  ];

  const purchaseOrderColumns: Column<PayableOrder>[] = [
    { key: 'orderNumber', label: t('finance.purchaseOrder') },
    { key: 'supplier', label: t('finance.supplier') },
    { key: 'status', label: t('finance.receiptStatus') },
    { key: 'orderTotal', label: t('finance.orderTotal'), render: (value) => formatCurrency(Number(value ?? 0)) },
    { key: 'paid', label: t('common.paid'), render: (value) => formatCurrency(Number(value ?? 0)) },
    {
      key: 'outstanding',
      label: t('finance.unpaidBalance'),
      render: (value) => (
        <span className="font-bold text-red-600 dark:text-red-400">
          {formatCurrency(Number(value ?? 0))}
        </span>
      ),
    },
    {
      key: 'dueDate',
      label: t('finance.due'),
      render: (value, order) => order.dueDate
        ? order.overdue
          ? <span className="text-red-600 dark:text-red-400">{formatDate(order.dueDate)}</span>
          : formatDate(order.dueDate)
        : 'Not set',
    },
  ];

  if (error) {
    return (
      <ErrorState
        error={error}
        retry={() => {
          void refetch();
        }}
      />
    );
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title={t('navigation.payables')}
        subtitle={t('finance.balancesOnGoodsAlreadyReceived')}
      />

      <div className="flex flex-wrap items-center gap-2 text-sm">
        <label htmlFor="payables-asof" className="text-gray-500 dark:text-gray-500">
          {t('finance.balancesAsAt')} </label>
        <input
          id="payables-asof"
          type="date"
          value={asOf}
          onChange={(event) => setAsOf(event.target.value)}
          className="rounded-md border border-gray-200 dark:border-gray-600 bg-white dark:bg-gray-800 px-2 py-1 text-sm text-gray-700 dark:text-gray-300"
        />
      </div>

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard
          title={t('finance.totalOwed')}
          value={formatCurrency(Number(totals.totalOutstanding ?? 0))}
          changeLabel="for goods received"
          color="red"
          icon={<Wallet size={20} />}
        />
        <StatCard
          title={t('common.overdue')}
          value={formatCurrency(Number(totals.overdueAmount ?? 0))}
          changeLabel="past the agreed due date"
          color="amber"
          icon={<AlertTriangle size={20} />}
        />
        <StatCard
          title={t('finance.suppliersOwed')}
          value={String(rows.length)}
          changeLabel="with a balance over zero"
          color="blue"
          icon={<Wallet size={20} />}
        />
        <StatCard
          title={t('finance.ordersPastDue')}
          value={String(rows.filter((r) => r.overdue).length)}
          changeLabel="suppliers concerned"
          color="purple"
          icon={<CalendarClock size={20} />}
        />
      </div>

      <DataTable<PayableRow>
        columns={columns}
        data={rows}
        loading={isLoading}
        searchable
        searchPlaceholder="Search suppliers..."
        actions={(row) => (
          <Button size="sm" variant="outline" onClick={() => startPayment(row)}>
            {t('finance.recordPayment')} </Button>
        )}
      />

      <section className="space-y-3">
        <h2 className="font-semibold">{t('finance.unpaidReceivedPurchaseOrders')}</h2>
        <DataTable<PayableOrder>
          columns={purchaseOrderColumns}
          data={payableOrders}
          loading={isLoading}
          searchable
          searchPlaceholder="Search purchase orders..."
          actions={(order) => {
            const supplierRow = rows.find((row) => row.supplier === order.supplier);
            return supplierRow ? (
              <Button size="sm" variant="outline" onClick={() => startPayment(supplierRow, order.id)}>
                {t('finance.payThisOrder')} </Button>
            ) : null;
          }}
          emptyTitle="No unpaid received purchase orders"
        />
      </section>

      {rows.length === 0 && !isLoading && (
        <Card>
          <CardContent className="py-6 text-center text-xs text-gray-500">
            {t('finance.nothingIsOwedToSuppliers')} {asOf}{t('finance.onlyGoodsThatHaveBeen')} </CardContent>
        </Card>
      )}

      <Modal
        open={open}
        onClose={close}
        title={`Pay ${selectedRow?.supplier ?? ''}`}
      >
        <form onSubmit={submit} className="space-y-4">
          <div className="space-y-1 rounded-lg bg-gray-50 p-3 text-xs dark:bg-gray-800">
            <div className="flex justify-between">
              <span className="text-gray-500">{t('finance.totalOwedToThisSupplier')}</span>
              <strong className="text-red-600 dark:text-red-400">
                {formatCurrency(selectedRow?.outstanding ?? 0)}
              </strong>
            </div>
          </div>

          <Select
            label={t('finance.againstWhichOrder')}
            placeholder={t('finance.chooseAnOrderToPay')}
            options={
              openOrders.length > 0
                ? openOrders.map((o) => ({ value: o.id, label: o.label }))
                : [{ value: '', label: t('finance.noUnpaidOrderLoaded') }]
            }
            value={selectedOrderId}
            onChange={(event) => {
              setSelectedOrderId(event.target.value);
              const order = payableOrders.find(
                (item) => String(item.id) === event.target.value,
              );
              if (order) {
                setAmount(String(order.outstanding));
              }
            }}
          />

          {openOrders.length === 0 && (
            <p className="text-xs text-amber-600 dark:text-amber-400">
              {t('finance.noUnpaidReceivedPurchaseOrders')} </p>
          )}

          <Input
            label={t('finance.transactionReference')}
            value={reference}
            onChange={(event) => setReference(event.target.value)}
            required
          />

          <Input
            label={`Amount paid (ETB)${
              selectedOrderId
                ? ` — this order has ${formatCurrency(outstandingOnOrder)} outstanding`
                : ''
            }`}
            type="number"
            min={0.01}
            step="0.01"
            value={amount}
            onChange={(event) => setAmount(event.target.value)}
            required
          />

          <Select
            label={t('finance.paymentChannel')}
            options={[
              { value: 'BANK', label: t('finance.bankTransfer') },
              { value: 'CASH', label: t('POS.cash') },
              { value: 'MOBILE', label: t('finance.mobileMoney') },
            ]}
            value={method}
            onChange={(event) => setMethod(event.target.value)}
          />

          <div className="flex justify-end gap-3 pt-2">
            <Button
              type="button"
              variant="outline"
              onClick={close}
              disabled={createPayment.isPending}
            >
              {t('common.cancel')} </Button>
            <Button
              type="submit"
              loading={createPayment.isPending}
              disabled={createPayment.isPending || !selectedOrderId}
            >
              {t('finance.recordPayment')} </Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}