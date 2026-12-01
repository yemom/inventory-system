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
import { formatCurrency, formatDate } from '@/lib/utils';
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

const CATEGORIES = ['Rent', 'Utilities', 'Salaries', 'Transport', 'Maintenance', 'Office Supplies', 'Marketing', 'Insurance', 'Other'];

const statusVariant: Record<string, 'success' | 'warning' | 'danger' | 'default'> = {
  APPROVED: 'success',
  PENDING: 'warning',
  REJECTED: 'danger',
};

export default function ExpensesPage() {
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
      toast('success', 'Expense recorded (awaiting approval)');
      setModalOpen(false);
      reset();
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', msg || 'Failed to record expense');
    }
  };

  const handleDecision = async (id: string | number, decision: 'approve' | 'reject') => {
    try {
      if (decision === 'approve') {
        await approve.mutateAsync({ id });
        toast('success', 'Expense approved');
      } else {
        await reject.mutateAsync({ id });
        toast('success', 'Expense rejected');
      }
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', msg || `Failed to ${decision} expense`);
    }
  };

  const confirmDelete = async () => {
    if (!deleteTarget) return;
    try {
      await remove.mutateAsync(String(deleteTarget.id));
      toast('success', 'Deleted');
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', msg || 'Delete failed');
    } finally {
      setDeleteTarget(null);
    }
  };

  const columns: Column<any>[] = [
    {
      key: 'transactionDate',
      label: 'Date',
      render: (_v, row) => formatDate(String(row.transactionDate || row.createdAt || row.date || '')),
    },
    { key: 'category', label: 'Category', render: v => <span className="font-medium text-gray-900 dark:text-gray-100">{String(v ?? '—')}</span> },
    { key: 'description', label: 'Description', render: v => String(v || '—') },
    { key: 'createdBy', label: 'Recorded By', render: (_v, row) => String(row.createdBy || row.paidBy || '—') },
    {
      key: 'status',
      label: 'Status',
      render: v => <Badge variant={statusVariant[String(v ?? '').toUpperCase()] ?? 'default'}>{String(v ?? 'PENDING')}</Badge>,
    },
    { key: 'amount', label: 'Amount', render: v => <span className="text-red-600 font-semibold">{formatCurrency(Number(v ?? 0))}</span> },
  ];

  if (error) return <ErrorState error={error} retry={refetch} />;

  return (
    <div>
      <PageHeader
        title="Expenses"
        actions={
          canCreate ? (
            <Button onClick={() => setModalOpen(true)}><Plus size={16} /> Record Expense</Button>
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
                    title="Approve expense"
                    aria-label="Approve expense"
                    onClick={() => void handleDecision(row.id, 'approve')}
                    disabled={approve.isPending || reject.isPending}
                    className="p-1.5 rounded hover:bg-emerald-50 text-emerald-600 disabled:opacity-50"
                  >
                    <Check size={15} />
                  </button>
                  <button
                    type="button"
                    title="Reject expense"
                    aria-label="Reject expense"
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
                  title="Delete expense"
                  aria-label="Delete expense"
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

      <Modal open={modalOpen} onClose={() => setModalOpen(false)} title="Record Expense">
        <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
          <Select label="Category" options={CATEGORIES.map((c: any) => ({ value: c, label: c }))} {...register('category', { required: true })} />
          <Input label="Description" {...register('description', { required: true })} />
          <Input label="Amount (ETB)" type="number" step="0.01" {...register('amount', { required: true, min: 0.01 })} />
          <Input label="Expense Date" type="date" defaultValue={new Date().toISOString().slice(0, 10)} {...register('transactionDate')} />
          <div className="flex justify-end gap-3 pt-2">
            <Button type="button" variant="outline" onClick={() => setModalOpen(false)}>Cancel</Button>
            <Button type="submit" loading={create.isPending}>Save</Button>
          </div>
        </form>
      </Modal>
      <ConfirmDialog open={!!deleteTarget} onClose={() => setDeleteTarget(null)} onConfirm={confirmDelete} title="Delete Expense" loading={remove.isPending} />
    </div>
  );
}
