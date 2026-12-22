'use client';
import React, { useState } from 'react';
import { Check, Plus, Trash2, X } from 'lucide-react';
import PageHeader from '@/components/ui/PageHeader';
import DataTable, { Column } from '@/components/ui/DataTable';
import Badge from '@/components/ui/Badge';
import Button from '@/components/ui/Button';
import Modal from '@/components/ui/Modal';
import Input from '@/components/ui/Input';
import Select from '@/components/ui/Select';
import ConfirmDialog from '@/components/ui/ConfirmDialog';
import ErrorState from '@/components/ui/ErrorState';
import { useLocale, getDisplayLabel } from '@/i18n';
import {
  useApproveExpense,
  useCreateExpense,
  useDeleteExpense,
  useExpenses,
  useRejectExpense,
} from '@/hooks/useFinance';
import { useToast } from '@/components/ui/ToastProvider';
import { useForm } from 'react-hook-form';
import type { Expense } from '@/lib/api/expensesApi';
import { useAuth } from '@/lib/auth/AuthProvider';

const CATEGORY_KEYS: Record<string, string> = {
  Rent: 'finance.categoryRent',
  Utilities: 'finance.categoryUtilities',
  Salaries: 'finance.categorySalaries',
  Transport: 'finance.categoryTransport',
  Maintenance: 'finance.categoryMaintenance',
  'Office Supplies': 'finance.categoryOfficeSupplies',
  Marketing: 'finance.categoryMarketing',
  Insurance: 'finance.categoryInsurance',
  Other: 'finance.categoryOther',
};

const statusVariant: Record<string, 'success' | 'warning' | 'danger' | 'default'> = {
  APPROVED: 'success',
  PENDING: 'warning',
  REJECTED: 'danger',
};

export default function ExpensesPage() {
  const { t, formatCurrency, formatDate } = useLocale();
  const { data: expenses = [], isLoading, error, refetch } = useExpenses();
  const create = useCreateExpense();
  const approve = useApproveExpense();
  const reject = useRejectExpense();
  const remove = useDeleteExpense();
  const { toast } = useToast();
  const { hasPermission } = useAuth();
  const canCreate = hasPermission('EXPENSE_CREATE');
  const canApprove = hasPermission('EXPENSE_APPROVE');
  const canDelete = hasPermission('EXPENSE_UPDATE');
  const [modalOpen, setModalOpen] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState<Expense | null>(null);

  const { register, handleSubmit, reset } = useForm();

  const onSubmit = async (data: any) => {
    try {
      await create.mutateAsync({
        ...data,
        amount: Number(data.amount),
        transactionDate: data.transactionDate || new Date().toISOString().slice(0, 10),
      });
      toast('success', t('finance.expenseRecorded'));
      setModalOpen(false);
      reset();
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', msg || t('finance.failedRecordExpense'));
    }
  };

  const handleDecision = async (id: string | number, decision: 'approve' | 'reject') => {
    try {
      if (decision === 'approve') {
        await approve.mutateAsync({ id });
        toast('success', t('finance.expenseApproved'));
      } else {
        await reject.mutateAsync({ id });
        toast('success', t('finance.expenseRejected'));
      }
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', msg || (decision === 'approve' ? t('finance.failedApproveExpense') : t('finance.failedRejectExpense')));
    }
  };

  const confirmDelete = async () => {
    if (!deleteTarget) return;
    try {
      await remove.mutateAsync(String(deleteTarget.id));
      toast('success', t('finance.expenseDeleted'));
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', msg || t('finance.expenseDeleteFailed'));
    } finally {
      setDeleteTarget(null);
    }
  };

  const columns: Column<any>[] = [
    {
      key: 'transactionDate',
      label: t('finance.date'),
      render: (_v, row) => formatDate(String(row.transactionDate || row.createdAt || row.date || '')),
    },
    { key: 'category', label: t('finance.category'), render: v => <span className="font-medium text-gray-900 dark:text-gray-100">{String(v ?? '—')}</span> },
    { key: 'description', label: t('finance.description'), render: v => String(v || '—') },
    { key: 'createdBy', label: t('finance.recordedBy'), render: (_v, row) => String(row.createdBy || row.paidBy || '—') },
    {
      key: 'status',
      label: t('common.status'),
      render: v => <Badge variant={statusVariant[String(v ?? '').toUpperCase()] ?? 'default'}>{getDisplayLabel(String(v ?? 'PENDING'), t)}</Badge>,
    },
    { key: 'amount', label: t('common.amount'), render: v => <span className="text-red-600 font-semibold">{formatCurrency(Number(v ?? 0))}</span> },
  ];

  if (error) return <ErrorState error={error} retry={refetch} />;

  return (
    <div>
      <PageHeader
        title={t('finance.expenses')}
        actions={
          canCreate ? (
            <Button onClick={() => setModalOpen(true)}><Plus size={16} /> {t('finance.recordExpense')}</Button>
          ) : undefined
        }
      />
      <DataTable
        columns={columns}
        data={expenses}
        loading={isLoading}
        searchable
        actions={row => {
          const isPending = String(row.status ?? '').toUpperCase() === 'PENDING';
          return (
            <div className="flex items-center justify-end gap-1">
              {canApprove && isPending && (
                <>
                  <button
                    type="button"
                    title={t('finance.approveExpense')}
                    aria-label={t('finance.approveExpense')}
                    onClick={() => void handleDecision(row.id, 'approve')}
                    disabled={approve.isPending || reject.isPending}
                    className="p-1.5 rounded hover:bg-emerald-50 text-emerald-600 disabled:opacity-50"
                  >
                    <Check size={15} />
                  </button>
                  <button
                    type="button"
                    title={t('finance.rejectExpense')}
                    aria-label={t('finance.rejectExpense')}
                    onClick={() => void handleDecision(row.id, 'reject')}
                    disabled={approve.isPending || reject.isPending}
                    className="p-1.5 rounded hover:bg-amber-50 text-amber-600 disabled:opacity-50"
                  >
                    <X size={15} />
                  </button>
                </>
              )}
              {canDelete && isPending && (
                <button
                  type="button"
                  title={t('finance.deleteExpense')}
                  aria-label={t('finance.deleteExpense')}
                  onClick={() => setDeleteTarget(row as unknown as Expense)}
                  className="p-1.5 rounded hover:bg-gray-100 text-red-500"
                >
                  <Trash2 size={15} />
                </button>
              )}
            </div>
          );
        }}
      />

      <Modal open={modalOpen} onClose={() => setModalOpen(false)} title={t('finance.recordExpense')}>
        <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
          <Select label={t('finance.category')} options={Object.keys(CATEGORY_KEYS).map((c: string) => ({ value: c, label: t(CATEGORY_KEYS[c]) }))} {...register('category', { required: true })} />
          <Input label={t('finance.description')} {...register('description', { required: true })} />
          <Input label={t('finance.amountEtb')} type="number" step="0.01" {...register('amount', { required: true, min: 0.01 })} />
          <Input label={t('finance.expenseDate')} type="date" defaultValue={new Date().toISOString().slice(0, 10)} {...register('transactionDate')} />
          <div className="flex justify-end gap-3 pt-2">
            <Button type="button" variant="outline" onClick={() => setModalOpen(false)}>{t('common.cancel')}</Button>
            <Button type="submit" loading={create.isPending}>{t('common.save')}</Button>
          </div>
        </form>
      </Modal>
      <ConfirmDialog open={!!deleteTarget} onClose={() => setDeleteTarget(null)} onConfirm={confirmDelete} title={t('finance.deleteExpense')} loading={remove.isPending} />
    </div>
  );
}
