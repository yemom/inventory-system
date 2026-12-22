'use client';
import { useLocale } from '@/i18n';

import { useRef, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Factory, PackageCheck, Plus, Wrench } from 'lucide-react';
import Button from '@/components/ui/Button';
import DataTable, { type Column } from '@/components/ui/DataTable';
import Input from '@/components/ui/Input';
import PageHeader from '@/components/ui/PageHeader';
import QueryErrorNotice from '@/components/ui/QueryErrorNotice';
import Select from '@/components/ui/Select';
import StatCard from '@/components/ui/StatCard';
import { useToast } from '@/components/ui/ToastProvider';
import { useAuth } from '@/lib/auth/AuthProvider';
import { extractErrorMessage } from '@/lib/api/response';
import { manufacturingApi, type Bom, type ProductionOrder } from '@/lib/api/manufacturingApi';
import { productsApi } from '@/lib/api/productsApi';
import { warehousesApi } from '@/lib/api/warehousesApi';

interface BomComponentForm {
  componentProductId: string;
  quantity: string;
}

export default function ManufacturingPage() {
  const { t } = useLocale();
  const queryClient = useQueryClient();
  const { toast } = useToast();
  const { hasPermission } = useAuth();
  const canManage = hasPermission('INVENTORY_ADJUST');
  const [productId, setProductId] = useState('');
  const [bomName, setBomName] = useState('');
  const [batchSize, setBatchSize] = useState('1');
  const [components, setComponents] = useState<BomComponentForm[]>([{ componentProductId: '', quantity: '1' }]);
  const [bomId, setBomId] = useState('');
  const [warehouseId, setWarehouseId] = useState('');
  const [targetQuantity, setTargetQuantity] = useState('1');
  const [expectedDate, setExpectedDate] = useState('');
  const orderRequestKey = useRef<string | null>(null);

  const boms = useQuery({ queryKey: ['manufacturing-boms'], queryFn: manufacturingApi.boms });
  const orders = useQuery({ queryKey: ['production-orders'], queryFn: manufacturingApi.orders });
  const products = useQuery({ queryKey: ['manufacturing-products'], queryFn: () => productsApi.list() });
  const warehouses = useQuery({ queryKey: ['manufacturing-warehouses'], queryFn: warehousesApi.list });
  const refresh = async () => Promise.all([
    queryClient.invalidateQueries({ queryKey: ['manufacturing-boms'] }),
    queryClient.invalidateQueries({ queryKey: ['production-orders'] }),
    queryClient.invalidateQueries({ queryKey: ['inventory'] }),
    queryClient.invalidateQueries({ queryKey: ['products'] }),
  ]);
  const showError = (title: string, error: unknown) =>
    toast('error', title, extractErrorMessage(error, 'The manufacturing request failed.'));

  const createBom = useMutation({
    mutationFn: () => manufacturingApi.createBom({
      productId: Number(productId),
      name: bomName,
      batchSize: Number(batchSize),
      items: components.map(item => ({
        componentProductId: Number(item.componentProductId),
        quantity: Number(item.quantity),
      })),
    }),
    onSuccess: async bom => {
      await refresh();
      setBomId(String(bom.id));
      setBomName('');
      setComponents([{ componentProductId: '', quantity: '1' }]);
      toast('success', 'Bill of material saved', `${bom.name} version ${bom.version} is active.`);
    },
    onError: error => showError('BOM creation failed', error),
  });
  const createOrder = useMutation({
    mutationFn: (idempotencyKey: string) => manufacturingApi.createOrder({
      bomId: Number(bomId),
      warehouseId: Number(warehouseId),
      quantity: Number(targetQuantity),
      expectedDate: expectedDate || undefined,
      idempotencyKey,
    }),
    onSuccess: async order => {
      await refresh();
      orderRequestKey.current = null;
      toast('success', 'Production order created', `${order.orderNumber} is ready for production.`);
    },
    onError: error => showError('Production order creation failed', error),
  });
  const orderAction = useMutation({
    mutationFn: ({ id, action }: { id: number; action: 'start' | 'complete' | 'cancel' }) => {
      if (action === 'start') return manufacturingApi.startOrder(id);
      if (action === 'complete') return manufacturingApi.completeOrder(id);
      return manufacturingApi.cancelOrder(id);
    },
    onSuccess: async order => {
      await refresh();
      toast('success', `Production order ${order.status.toLowerCase()}`, order.orderNumber);
    },
    onError: error => showError('Production order update failed', error),
  });

  const activeProducts = (products.data ?? []).filter(product => product.active);
  const productOptions = activeProducts.map(product => ({
    value: String(product.id), label: `${product.name} (${product.sku})`,
  }));
  const bomOptions = (boms.data ?? []).filter(bom => bom.status === 'ACTIVE').map(bom => ({
    value: String(bom.id), label: `${bom.name} — ${bom.productName} v${bom.version} (batch ${bom.batchSize})`,
  }));
  const warehouseOptions = (warehouses.data ?? []).filter(warehouse => warehouse.active).map(warehouse => ({
    value: String(warehouse.id), label: warehouse.name,
  }));
  const selectedBom = boms.data?.find(bom => String(bom.id) === bomId);
  const loadErrors = [
    { resource: 'Bills of material', failed: boms.isError, error: boms.error },
    { resource: 'Production orders', failed: orders.isError, error: orders.error },
    { resource: 'Products', failed: products.isError, error: products.error },
    { resource: 'Warehouses', failed: warehouses.isError, error: warehouses.error },
  ];

  const bomColumns: Column<Bom>[] = [
    { key: 'name', label: t('manufacturing.bom') },
    { key: 'productName', label: t('manufacturing.finishedProduct') },
    { key: 'version', label: t('manufacturing.version') },
    { key: 'batchSize', label: t('manufacturing.batchSize') },
    { key: 'status', label: t('common.status') },
    { key: 'items', label: t('manufacturing.components'), render: value => String(Array.isArray(value) ? value.length : 0) },
  ];
  const orderColumns: Column<ProductionOrder>[] = [
    { key: 'orderNumber', label: t('manufacturing.order') },
    { key: 'productName', label: t('manufacturing.finishedProduct') },
    { key: 'warehouseName', label: t('inventory.warehouse') },
    { key: 'targetQuantity', label: t('manufacturing.target') },
    { key: 'completedQuantity', label: t('common.completed') },
    { key: 'totalMaterialCost', label: t('manufacturing.materialCost'), render: value => new Intl.NumberFormat('en-ET', { style: 'currency', currency: 'ETB' }).format(Number(value ?? 0)) },
    { key: 'status', label: t('common.status') },
    { key: 'expectedDate', label: t('manufacturing.dueDate') },
  ];

  return (
    <div className="space-y-6">
      <PageHeader title={t('common.roleManufacturing')} subtitle={t('manufacturing.versionedDiscreteBillsOfMaterial')} />
      <QueryErrorNotice errors={loadErrors} />
      <div className="grid gap-4 sm:grid-cols-3">
        <StatCard title={t('manufacturing.activeBoms')} value={boms.data?.filter(item => item.status === 'ACTIVE').length ?? '…'} icon={<Wrench size={20} />} color="blue" />
        <StatCard title={t('manufacturing.openProductionOrders')} value={orders.data?.filter(item => ['PLANNED', 'IN_PROGRESS'].includes(item.status)).length ?? '…'} icon={<Factory size={20} />} color="amber" />
        <StatCard title={t('manufacturing.completedOrders')} value={orders.data?.filter(item => item.status === 'COMPLETED').length ?? '…'} icon={<PackageCheck size={20} />} color="emerald" />
      </div>

      {canManage && (
        <section className="grid gap-6 xl:grid-cols-2">
          <form className="space-y-3 rounded-xl border border-gray-200 bg-white p-4 dark:border-gray-700 dark:bg-gray-800"
            onSubmit={event => { event.preventDefault(); createBom.mutate(); }}>
            <h2 className="font-semibold">{t('manufacturing.createBillOfMaterial')}</h2>
            <Select label={t('manufacturing.finishedProduct')} options={productOptions} placeholder={t('manufacturing.selectOutputProduct')} value={productId} onChange={event => setProductId(event.target.value)} required />
            <div className="grid gap-3 sm:grid-cols-2">
              <Input label={t('manufacturing.bomName')} value={bomName} onChange={event => setBomName(event.target.value)} required />
              <Input label={t('manufacturing.batchSize')} type="number" min="1" step="1" value={batchSize} onChange={event => setBatchSize(event.target.value)} required />
            </div>
            <div className="space-y-3">
              {components.map((component, index) => (
                <div key={index} className="grid items-end gap-3 sm:grid-cols-[1fr_140px_auto]">
                  <Select label={`Component ${index + 1}`} options={productOptions.filter(option => option.value !== productId)} placeholder={t('manufacturing.selectComponent')}
                    value={component.componentProductId}
                    onChange={event => setComponents(current => current.map((item, row) =>
                      row === index ? { ...item, componentProductId: event.target.value } : item))}
                    required />
                  <Input label={t('manufacturing.quantityPerBatch')} type="number" min="1" step="1" value={component.quantity}
                    onChange={event => setComponents(current => current.map((item, row) =>
                      row === index ? { ...item, quantity: event.target.value } : item))}
                    required />
                  {components.length > 1 && <Button type="button" variant="outline" onClick={() => setComponents(current => current.filter((_, row) => row !== index))}>{t('manufacturing.remove')}</Button>}
                </div>
              ))}
              <Button type="button" variant="outline" onClick={() => setComponents(current => [...current, { componentProductId: '', quantity: '1' }])}>
                <Plus size={14} />{t('manufacturing.addComponent')} </Button>
            </div>
            <Button type="submit" disabled={!productId || !bomName.trim() || components.some(item => !item.componentProductId || Number(item.quantity) <= 0) || createBom.isPending} loading={createBom.isPending}>{t('manufacturing.saveBom')}</Button>
          </form>

          <form className="space-y-3 rounded-xl border border-gray-200 bg-white p-4 dark:border-gray-700 dark:bg-gray-800"
            onSubmit={event => {
              event.preventDefault();
              orderRequestKey.current ??= `prod-${crypto.randomUUID()}`;
              createOrder.mutate(orderRequestKey.current);
            }}>
            <h2 className="font-semibold">{t('manufacturing.planProductionOrder')}</h2>
            <Select label={t('manufacturing.activeBom')} options={bomOptions} placeholder={t('manufacturing.selectBom')} value={bomId} onChange={event => setBomId(event.target.value)} required />
            <Select label={t('inventory.warehouse')} options={warehouseOptions} placeholder={t('inventory.selectWarehouse')} value={warehouseId} onChange={event => setWarehouseId(event.target.value)} required />
            <Input label={t('manufacturing.productionQuantity')} type="number" min={selectedBom?.batchSize ?? 1} step={selectedBom?.batchSize ?? 1}
              hint={selectedBom ? `Must be in multiples of batch size ${selectedBom.batchSize}.` : undefined}
              value={targetQuantity} onChange={event => setTargetQuantity(event.target.value)} required />
            <Input label={t('manufacturing.expectedCompletionDate')} type="date" value={expectedDate} onChange={event => setExpectedDate(event.target.value)} />
            <Button type="submit" disabled={!bomId || !warehouseId || Number(targetQuantity) <= 0 || createOrder.isPending} loading={createOrder.isPending}>{t('manufacturing.createProductionOrder')}</Button>
          </form>
        </section>
      )}

      {!canManage && <p className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-800">{t('manufacturing.youHaveReadOnlyAccess')}</p>}

      <section className="space-y-3">
        <h2 className="font-semibold">{t('manufacturing.billsOfMaterial')}</h2>
        <DataTable columns={bomColumns} data={boms.data ?? []} loading={boms.isLoading} searchable emptyTitle="No bills of material" />
      </section>
      <section className="space-y-3">
        <h2 className="font-semibold">{t('manufacturing.productionOrders2')}</h2>
        <DataTable columns={orderColumns} data={orders.data ?? []} loading={orders.isLoading} searchable
          actions={order => canManage && ['PLANNED', 'IN_PROGRESS'].includes(order.status) ? (
            <div className="flex justify-end gap-1">
              {order.status === 'PLANNED' && <Button size="sm" variant="outline" onClick={() => orderAction.mutate({ id: order.id, action: 'start' })}>{t('manufacturing.start')}</Button>}
              <Button size="sm" onClick={() => orderAction.mutate({ id: order.id, action: 'complete' })} disabled={orderAction.isPending}>{t('manufacturing.complete')}</Button>
              <Button size="sm" variant="outline" onClick={() => orderAction.mutate({ id: order.id, action: 'cancel' })}>{t('common.cancel')}</Button>
            </div>
          ) : null}
          emptyTitle="No production orders" />
      </section>
    </div>
  );
}
