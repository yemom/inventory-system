'use client';
import { useLocale } from '@/i18n';

import React, { useMemo, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Check, Eye, RotateCcw, X } from 'lucide-react';

import PageHeader from '@/components/ui/PageHeader';
import DataTable, { Column } from '@/components/ui/DataTable';
import Badge from '@/components/ui/Badge';
import Button from '@/components/ui/Button';
import Modal from '@/components/ui/Modal';
import Input from '@/components/ui/Input';
import Select from '@/components/ui/Select';
import { Card, CardContent } from '@/components/ui/Card';
import { formatCurrency, formatDate } from '@/lib/utils';
import { returnsApi } from '@/lib/api/aiApi';
import { useSales } from '@/hooks/useSales';
import { useAuth } from '@/lib/auth/AuthProvider';
import { useToast } from '@/components/ui/ToastProvider';

/**
 * Customer returns.
 *
 * <h2>What changed and why it mattered</h2>
 *
 * <p>This screen used to keep its records in {@code localStorage}. That is not
 * a small limitation — it meant a return existed on the machine that typed it
 * and nowhere else, so it appeared in no report, was lost when the browser
 * cleared its storage, and could not be audited. Worse, the stock side was
 * faked: it posted a bare inventory adjustment with the return reference in the
 * note, so the ledger showed unexplained stock appearing and disappearing, and
 * the financial side was absent entirely. A return that reverses a sale has to
 * reverse the revenue too, or the margin for that month is simply wrong.
 *
 * <p>Returns are now documents on the server. Raising one records what is being
 * returned and against which sale; approving one is a separate human decision
 * that posts both the stock movement and the financial reversal. That split is
 * deliberate: accepting goods back is a judgement about whether they are
 * resellable, and an unreviewed return should not have moved any balances.
 *
 * <p>The refund is a further, explicit step. Nothing here pays anyone on its own.
 */

/** Reasons a customer might return goods. */
const REASONS = [
  { value: 'DAMAGED', labelKey: 'sales.reasonDamagedGoods' },
  { value: 'WRONG_ITEM', labelKey: 'sales.reasonWrongItem' },
  { value: 'NOT_AS_DESCRIBED', labelKey: 'sales.reasonNotAsDescribed' },
  { value: 'CHANGE_OF_MIND', labelKey: 'sales.reasonChangedMind' },
  { value: 'EXPIRED', labelKey: 'sales.reasonExpired' },
  { value: 'OTHER', labelKey: 'common.other' },
];

interface ReturnLine {
  id: number | string;
  productName: string;
  productSku: string;
  quantity: number;
  quantityReturned: number;
  unitPrice: number;
  unitCost: number;
}

export default function SalesReturnsPage() {
  const { t } = useLocale();
  const { toast } = useToast();
  const { hasPermission } = useAuth();
  const qc = useQueryClient();

  const [status, setStatus] = useState('ALL');
  const [open, setOpen] = useState(false);
  const [detail, setDetail] = useState<any>(null);

  // Which sale the return is raised against.
  const [saleId, setSaleId] = useState('');
  const [lines, setLines] = useState<Record<string, number>>({});
  const [reason, setReason] = useState('DAMAGED');
  const [notes, setNotes] = useState('');

  const { data: returns = [], isLoading, error, refetch } = useQuery({
    queryKey: ['returns', status],
    queryFn: () =>
      returnsApi.list(
        status === 'ALL' ? undefined : { status },
      ) as Promise<any[]>,
    retry: false,
  });

  // Only sales with something still returnable. A fully returned order is not
  // offered, because the server will refuse it anyway and an error after the
  // form is filled in is a poor way to learn that.
  const { data: sales = [] } = useSales();
  const returnableSales = useMemo(
    () =>
      (sales as any[]).filter((sale) => {
        if (String(sale.status ?? '').toUpperCase() === 'CANCELLED') return false;
        return (sale.items ?? []).some(
          (item: any) =>
            Number(item.quantity ?? 0) - Number(item.quantityReturned ?? 0) > 0,
        );
      }),
    [sales],
  );

  const selectedSale = useMemo(
    () =>
      (returnableSales as any[]).find((s) => String(s.id) === saleId) ?? null,
    [returnableSales, saleId],
  );

  const selectedLines: ReturnLine[] = useMemo(() => {
    if (!selectedSale) return [];
    return (selectedSale.items ?? []).map((item: any) => ({
      id: item.id,
      productName: item.productName ?? item.product?.name ?? '—',
      productSku: item.productSku ?? item.product?.sku ?? '',
      quantity: Number(item.quantity ?? 0),
      quantityReturned: Number(item.quantityReturned ?? 0),
      unitPrice: Number(item.unitPrice ?? 0),
      unitCost: Number(item.unitCost ?? item.product?.purchasePrice ?? 0),
    }));
  }, [selectedSale]);

  const reset = () => {
    setOpen(false);
    setSaleId('');
    setLines({});
    setReason('DAMAGED');
    setNotes('');
  };

  const raise = useMutation({
    mutationFn: () =>
      returnsApi.salesReturns(
        saleId,
        Object.entries(lines)
          .filter(([, quantity]) => quantity > 0)
          .map(([itemId, quantity]) => ({
            itemId: Number(itemId),
            quantity,
          })),
        reason,
        notes || undefined,
      ),
    onSuccess: () => {
      toast(
        'success',
        'Return raised',
        'It is now awaiting approval. Nothing has been restocked or refunded yet.',
      );
      reset();
      void qc.invalidateQueries({ queryKey: ['returns'] });
    },
    onError: (err: any) => {
      toast(
        'error',
        'Return not recorded',
        err?.response?.data?.message ?? err?.message ?? 'Please try again.',
      );
    },
  });

  const decide = useMutation({
    mutationFn: (input: { id: number | string; approve: boolean }) =>
      input.approve
        ? returnsApi.approve(input.id)
        : returnsApi.reject(input.id),
    onSuccess: (_data, input) => {
      toast(
        'success',
        input.approve ? 'Return approved' : 'Return rejected',
        input.approve
          ? 'Stock has been returned to the warehouse and the sale reversed.'
          : 'Nothing was restocked. The return is on file as rejected.',
      );
      setDetail(null);
      void qc.invalidateQueries({ queryKey: ['returns'] });
    },
    onError: (err: any) => {
      toast(
        'error',
        'Decision not recorded',
        err?.response?.data?.message ?? err?.message ?? 'Please try again.',
      );
    },
  });

  const statusVariant = (value: string) =>
    value === 'APPROVED'
      ? 'success'
      : value === 'REJECTED'
        ? 'danger'
        : 'warning';

  const columns: Column<any>[] = [
    {
      key: 'reference',
      label: t('purchases.return'),
      render: (v) => (
        <span className="font-mono text-xs text-blue-600">{String(v)}</span>
      ),
    },
    {
      key: 'originalReference',
      label: t('sales.againstSale'),
      render: (v) => <span className="font-mono text-xs">{String(v)}</span>,
    },
    {
      key: 'transactionDate',
      label: t('accounting.date'),
      render: (v) => formatDate(String(v ?? '').slice(0, 10)),
    },
    {
      key: 'reason',
      label: t('accounting.reason'),
      render: (v) => String(v ?? '—').replace(/_/g, ' '),
    },
    {
      key: 'status',
      label: t('common.status'),
      render: (v) => (
        <Badge variant={statusVariant(String(v)) as any}>{String(v)}</Badge>
      ),
    },
    {
      key: 'actions',
      label: '',
      render: (_, row) => (
        <Button size="sm" variant="ghost" onClick={() => setDetail(row)}>
          <Eye size={14} /> {t('accounting.details')} </Button>
      ),
    },
  ];

  if (error) {
    return (
      <Card>
        <CardContent className="py-6 text-center text-sm text-gray-500">
          {t('sales.returnsCouldNotBeLoaded')} <div className="mt-3">
            <Button variant="outline" size="sm" onClick={() => refetch()}>
              {t('dashboard.tryAgain')} </Button>
          </div>
        </CardContent>
      </Card>
    );
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title={t('sales.salesReturns')}
        subtitle={t('sales.returnsAreDocumentsOnThe')}
        actions={
          <Button
            size="sm"
            onClick={() => setOpen(true)}
            disabled={!hasPermission('RETURN_CREATE')}
          >
            <RotateCcw size={14} /> {t('purchases.raiseAReturn')} </Button>
        }
      />

      <div className="flex items-center gap-2">
        <label htmlFor="return-status" className="text-sm text-gray-500">
          {t('purchases.show')} </label>
        <Select
          id="return-status"
          options={[
            { value: 'ALL', label: t('purchases.allReturns') },
            { value: 'PENDING', label: t('purchases.awaitingApproval') },
            { value: 'APPROVED', label: t('common.approved') },
            { value: 'REJECTED', label: t('common.rejected') },
          ]}
          value={status}
          onChange={(event) => setStatus(event.target.value)}
          className="w-48 text-sm"
        />
      </div>

      <DataTable
        columns={columns}
        data={returns}
        loading={isLoading}
        searchable
        searchPlaceholder="Search returns..."
      />

      {returns.length === 0 && !isLoading && (
        <Card>
          <CardContent className="py-6 text-center text-xs text-gray-500">
            {t('sales.noSalesReturnsRecordedThis')} </CardContent>
        </Card>
      )}

      {/* ── Raise ─────────────────────────────────────────────────────── */}
      <Modal open={open} onClose={reset} title={t('sales.raiseASalesReturn')}>
        <div className="space-y-4">
          <Select
            label={t('sales.againstWhichSale')}
            options={
              returnableSales.length > 0
                ? (returnableSales as any[]).map((s) => ({
                    value: String(s.id),
                    label: `${s.orderNumber ?? s.reference ?? s.id} — ${
                      s.customerName ?? 'Walk-in customer'
                    }`,
                  }))
                : [{ value: '', label: t('sales.noSaleHasAnythingReturnable') }]
            }
            value={saleId}
            onChange={(event) => {
              setSaleId(event.target.value);
              setLines({});
            }}
          />

          {selectedLines.length > 0 && (
            <fieldset className="space-y-2">
              <legend className="text-sm font-medium text-gray-700 dark:text-gray-300">
                {t('sales.whatIsBeingReturned')} </legend>
              {selectedLines.map((line) => {
                const remaining =
                  line.quantity - line.quantityReturned;
                return (
                  <div
                    key={line.id}
                    className="flex items-center justify-between gap-3 rounded-lg border border-gray-200 dark:border-gray-700 px-3 py-2"
                  >
                    <div className="min-w-0">
                      <p className="text-sm text-gray-800 dark:text-gray-200 truncate">
                        {line.productName}
                      </p>
                      <p className="text-[11px] text-gray-500">
                        {remaining} {t('purchases.of')} {line.quantity} {t('sales.stillReturnable')}{' '}
                        {formatCurrency(line.unitPrice)} {t('sales.each')} </p>
                    </div>
                    <Input
                      type="number"
                      min={0}
                      max={remaining}
                      value={lines[String(line.id)] ?? 0}
                      onChange={(event) => {
                        const next = Math.max(
                          0,
                          Math.min(remaining, Number(event.target.value) || 0),
                        );
                        setLines((current) => ({
                          ...current,
                          [String(line.id)]: next,
                        }));
                      }}
                      className="w-20"
                      aria-label={`Quantity returned for ${line.productName}`}
                    />
                  </div>
                );
              })}
            </fieldset>
          )}

          <Select
            label={t('accounting.reason')}
            options={REASONS.map((r) => ({ value: r.value, label: t(r.labelKey) }))}
            value={reason}
            onChange={(event) => setReason(event.target.value)}
          />

          <Input
            label={t('purchases.notesOptional')}
            value={notes}
            onChange={(event) => setNotes(event.target.value)}
          />

          <div className="rounded-lg bg-blue-50 dark:bg-blue-900/20 px-3 py-2 text-xs text-blue-800 dark:text-blue-200">
            {t('sales.raisingAReturnRecordsThe')} </div>

          <div className="flex justify-end gap-3">
            <Button variant="outline" onClick={reset}>
              {t('common.cancel')} </Button>
            <Button
              onClick={() => raise.mutate()}
              loading={raise.isPending}
              disabled={
                raise.isPending ||
                !saleId ||
                Object.values(lines).every((q) => q <= 0)
              }
            >
              {t('purchases.raiseReturn')} </Button>
          </div>
        </div>
      </Modal>

      {/* ── Detail and decision ────────────────────────────────────────── */}
      <Modal
        open={detail !== null}
        onClose={() => setDetail(null)}
        title={detail ? `Return ${detail.reference}` : ''}
      >
        {detail && (
          <div className="space-y-4">
            <dl className="grid grid-cols-2 gap-x-4 gap-y-2 text-sm">
              <Term label={t('sales.againstSale')} value={String(detail.originalReference)} />
              <Term label={t('common.status')} value={String(detail.status)} />
              <Term label={t('accounting.reason')} value={String(detail.reason ?? '—').replace(/_/g, ' ')} />
              <Term
                label={t('accounting.date')}
                value={formatDate(String(detail.transactionDate ?? '').slice(0, 10))}
              />
            </dl>

            {(detail.items ?? []).length > 0 && (
              <table className="w-full text-sm">
                <thead>
                  <tr className="text-left text-xs uppercase text-gray-500">
                    <th className="py-1.5">{t('purchases.item')}</th>
                    <th className="py-1.5 text-right">{t('inventory.qty')}</th>
                    <th className="py-1.5 text-right">{t('sales.unit')}</th>
                    <th className="py-1.5 text-right">{t('purchases.value')}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-gray-100 dark:divide-gray-700/50">
                  {(detail.items ?? []).map((item: any) => (
                    <tr key={item.id}>
                      <td className="py-1.5 text-gray-700 dark:text-gray-300">
                        {item.productName ?? item.product?.name ?? '—'}
                      </td>
                      <td className="py-1.5 text-right tabular-nums">
                        {item.quantity}
                      </td>
                      <td className="py-1.5 text-right tabular-nums">
                        {formatCurrency(Number(item.unitPrice ?? 0))}
                      </td>
                      <td className="py-1.5 text-right tabular-nums">
                        {formatCurrency(
                          Number(item.unitPrice ?? 0) * Number(item.quantity ?? 0),
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}

            {detail.notes && (
              <p className="text-xs text-gray-500">{detail.notes}</p>
            )}

            {detail.status === 'PENDING' &&
              (hasPermission('RETURN_APPROVE') ? (
                <div className="flex justify-end gap-2 pt-2 border-t border-gray-200 dark:border-gray-700">
                  <Button
                    variant="outline"
                    onClick={() => decide.mutate({ id: detail.id, approve: false })}
                    disabled={decide.isPending}
                  >
                    <X size={14} /> {t('compliance.reject')} </Button>
                  <Button
                    onClick={() => decide.mutate({ id: detail.id, approve: true })}
                    disabled={decide.isPending}
                  >
                    <Check size={14} /> {t('sales.approveAndRestock')} </Button>
                </div>
              ) : (
                <p className="text-xs text-gray-500 border-t border-gray-200 dark:border-gray-700 pt-3">
                  {t('purchases.thisReturnIsAwaitingApproval')} </p>
              ))}

            {detail.status !== 'PENDING' && (
              <p className="text-xs text-gray-500 border-t border-gray-200 dark:border-gray-700 pt-3">
                {t('purchases.thisReturnHasAlreadyBeen')} {String(detail.status).toLowerCase()}.
                {detail.decisionNote && ` Reason: ${detail.decisionNote}`}
              </p>
            )}
          </div>
        )}
      </Modal>
    </div>
  );
}

function Term({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <dt className="text-xs text-gray-500">{label}</dt>
      <dd className="text-gray-800 dark:text-gray-200">{value}</dd>
    </div>
  );
}