'use client';
import { useLocale } from '@/i18n';
import React, { useEffect, useState } from 'react';
import PageHeader from '@/components/ui/PageHeader';
import DataTable, { Column } from '@/components/ui/DataTable';
import Badge from '@/components/ui/Badge';
import Button from '@/components/ui/Button';
import Modal from '@/components/ui/Modal';
import Input from '@/components/ui/Input';
import Select from '@/components/ui/Select';
import Textarea from '@/components/ui/Textarea';
import ErrorState from '@/components/ui/ErrorState';
import { useInventory, useStockAdjust } from '@/hooks/useInventory';
import { useWarehouses } from '@/hooks/useWarehouses';
import { useToast } from '@/components/ui/ToastProvider';
import { extractErrorMessage } from '@/lib/api/response';
import { Plus } from 'lucide-react';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { zodResolver } from '@hookform/resolvers/zod';
import type { StockMovement } from '@/lib/api/inventoryApi';

/**
 * The warehouse is mandatory in the form even though the DTO marks it
 * optional: with more than one active warehouse the backend correctly refuses
 * an unattributed movement (409 WAREHOUSE_REQUIRED). Asking here is what turns
 * that conflict into a normal, valid submission.
 */
const schema = z.object({
  productId: z.coerce.number().int().positive('Product required'),
  warehouseId: z.coerce.number().int().positive('Warehouse required'),
  qty: z.coerce.number().int().refine(v => v !== 0, 'Quantity cannot be zero'),
  note: z.string().min(2, 'Reason is required'),
});
type FormInput = z.input<typeof schema>;
type FormData = z.output<typeof schema>;

export default function AdjustmentsPage() {
  const { t } = useLocale();
  const { data: products = [], isLoading, error, refetch } = useInventory();
  const { data: warehouses = [] } = useWarehouses();
  const adjust = useStockAdjust();
  const { toast } = useToast();
  const [modalOpen, setModalOpen] = useState(false);

  const {
    register,
    handleSubmit,
    reset,
    getValues,
    setValue,
    formState: { errors },
  } = useForm<FormInput, unknown, FormData>({ resolver: zodResolver(schema) });

  // With a single warehouse there is no ambiguity to ask the user about.
  useEffect(() => {
    if (warehouses.length === 1 && !getValues('warehouseId')) {
      setValue('warehouseId', warehouses[0].id as unknown as FormInput['warehouseId']);
    }
  }, [warehouses, getValues, setValue]);

  const onSubmit = async (data: FormData) => {
    try {
      const movement = await adjust.mutateAsync({
        productId: data.productId,
        warehouseId: data.warehouseId,
        qty: data.qty,
        note: data.note,
        reason: data.note,
      }) as StockMovement;

      if (movement?.status === 'PENDING') {
        toast(
          'info',
          'Adjustment submitted for approval',
          'Stock has not changed yet. An authorized reviewer must approve it.',
        );
      } else {
        toast('success', 'Stock adjusted successfully');
      }
      setModalOpen(false);
      reset();
    } catch (err) {
      // Keep the dialog and every entered value so a 409/400 can be corrected.
      toast('error', 'Adjustment failed', extractErrorMessage(err, 'Unable to record the adjustment.'));
    }
  };

  const columns: Column<any>[] = [
    { key: 'name', label: t('CRM.product'), render: (_, row) => (
      <div><p className="font-medium">{String(row.name)}</p><p className="text-xs text-gray-500">{String(row.sku)}</p></div>
    )},
    { key: 'category', label: t('products.category') },
    { key: 'quantity', label: t('inventory.currentStock'), render: (v, row) => {
      const qty = Number(v); const rl = Number(row.reorderLevel);
      return <Badge variant={qty === 0 ? 'danger' : qty <= rl ? 'warning' : 'success'}>{qty} {String(row.unit)}</Badge>;
    }},
    { key: 'reorderLevel', label: t('inventory.reorderAt') },
  ];

  if (error) return <ErrorState error={error} retry={refetch} />;

  return (
    <div>
      <PageHeader
        title={t('navigation.adjustments')}
        subtitle={t('inventory.manuallyAdjustStockForLosses')}
        actions={<Button onClick={() => setModalOpen(true)}><Plus size={16} /> {t('inventory.newAdjustment')}</Button>}
      />
      <DataTable columns={columns} data={products} loading={isLoading} searchable />

      <Modal
        open={modalOpen}
        onClose={() => !adjust.isPending && setModalOpen(false)}
        title={t('inventory.newStockAdjustment')}
      >
        <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
          <Select
            label={t('CRM.product')}
            options={products.map((p: any) => ({ value: String(p.id), label: `${p.name} (${p.quantity} ${p.unit})` }))}
            placeholder={t('CRM.selectProduct')}
            error={errors.productId?.message}
            {...register('productId')}
          />
          <Select
            label={t('inventory.warehouse')}
            options={warehouses.map((w: any) => ({ value: String(w.id), label: w.name }))}
            placeholder={t('inventory.selectWarehouse')}
            error={errors.warehouseId?.message}
            {...register('warehouseId')}
          />
          <Input
            label={t('inventory.quantityPositiveAddNegativeRemove')}
            type="number"
            placeholder={t('inventory.eG5ForLoss')}
            error={errors.qty?.message}
            {...register('qty')}
          />
          <Textarea
            label={t('inventory.reasonNote')}
            placeholder={t('inventory.eGDamagedGoodsInventory')}
            error={errors.note?.message}
            {...register('note')}
          />
          <div className="flex justify-end gap-3">
            <Button
              type="button"
              variant="outline"
              onClick={() => setModalOpen(false)}
              disabled={adjust.isPending}
            >
              {t('common.cancel')} </Button>
            <Button type="submit" loading={adjust.isPending}>{t('inventory.applyAdjustment')}</Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
