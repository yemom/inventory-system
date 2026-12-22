'use client';
import React, { useState, useEffect } from 'react';
import { Plus, Edit, Trash2, Package } from 'lucide-react';
import PageHeader from '@/components/ui/PageHeader';
import DataTable, { Column } from '@/components/ui/DataTable';
import Badge from '@/components/ui/Badge';
import Button from '@/components/ui/Button';
import Modal from '@/components/ui/Modal';
import Input from '@/components/ui/Input';
import Select from '@/components/ui/Select';
import ConfirmDialog from '@/components/ui/ConfirmDialog';
import ErrorState from '@/components/ui/ErrorState';
import { useProducts, useCreateProduct, useUpdateProduct, useDeleteProduct } from '@/hooks/useProducts';
import { useToast } from '@/components/ui/ToastProvider';
import { categoriesApi, Category } from '@/lib/api/categoriesApi';
import type { Product } from '@/lib/api/productsApi';
import { warehousesApi, type Warehouse } from '@/lib/api/warehousesApi';
import { useLocale } from '@/i18n';

export default function ProductsPage() {
  const { t, formatCurrency: formatLocalizedCurrency, formatNumber } = useLocale();
  const { data: products = [], isLoading, error, refetch } = useProducts();
  const createProduct = useCreateProduct();
  const updateProduct = useUpdateProduct();
  const deleteProduct = useDeleteProduct();
  const { toast } = useToast();
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<Product | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<Product | null>(null);
  const [categories, setCategories] = useState<Category[]>([]);
  const [categoriesFailed, setCategoriesFailed] = useState(false);
  // Set while a save is in flight. The submit button is disabled while this is
  // true, so a second click cannot send a second POST: the mutation is async,
  // so two clicks arrive before the first resolves and create two products with
  // the same name. (The sale and purchase forms already guarded this.)
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    categoriesApi.list()
      .then(setCategories)
      .catch(() => setCategoriesFailed(true));
  }, []);

  // Only matters when there is a choice to make. A failure is silent: the form
  // still works, and the backend resolves a single warehouse on its own.
  useEffect(() => {
    let mounted = true;
    warehousesApi
      .list()
      .then((data) => {
        if (!mounted) return;
        const active = (Array.isArray(data) ? data : []).filter((w) => w.active);
        setWarehouses(active);
        setOpeningWarehouseId(active.length === 1 ? active[0].id : null);
      })
      .catch(() => {
        if (mounted) setWarehouses([]);
      });
    return () => {
      mounted = false;
    };
  }, []);

  // Form states
  const [name, setName] = useState('');
  const [sku, setSku] = useState('');
  const [barcode, setBarcode] = useState('');
  const [categoryId, setCategoryId] = useState('');
  const [purchasePrice, setPurchasePrice] = useState('0');
  const [sellingPrice, setSellingPrice] = useState('0');
  const [reorderLevel, setReorderLevel] = useState('10');
  const [initialQuantity, setInitialQuantity] = useState('0');

  /*
   * Where a new product's opening stock lives. Only shown when the business has
   * more than one warehouse; with a single location the backend resolves it and
   * the question would have no answer to give.
   */
  const [warehouses, setWarehouses] = useState<Warehouse[]>([]);
  const [openingWarehouseId, setOpeningWarehouseId] = useState<number | null>(null);
  const [active, setActive] = useState('true');

  const openCreate = () => { 
    setEditing(null); 
    setName(''); setSku(''); setBarcode(''); setCategoryId(''); 
    setPurchasePrice('0'); setSellingPrice('0'); setReorderLevel('10');
    setInitialQuantity('0');
    setActive('true');
    setModalOpen(true); 
  };
  
  const openEdit = (p: Product) => { 
    setEditing(p); 
    setName(p.name); setSku(p.sku); setBarcode(p.barcode || ''); 
    setCategoryId(p.categoryId ? String(p.categoryId) : ''); 
    // `!= null` rather than `|| 0`: an absent price used to render as "NaN".
    setPurchasePrice(p.purchasePrice != null ? String(p.purchasePrice) : '0');
    setSellingPrice(p.sellingPrice != null ? String(p.sellingPrice) : '0');
    setReorderLevel(p.reorderLevel != null ? String(p.reorderLevel) : '0');
    // Read-only reference while editing. Quantity on hand moves through stock
    // movements, never by editing the product row.
    setInitialQuantity(String(p.quantity ?? 0));
    setActive(p.active ? 'true' : 'false');
    setModalOpen(true); 
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (saving) return;
    if (!categoryId) {
      // The categories themselves may have failed to load, in which case the
      // list is empty and "select a category" is the wrong thing to say.
      toast('error', t('validation.validationError'),
        categoriesFailed
          ? t('products.categoriesLoadFailed')
          : t('products.selectCategoryRequired'));
      return;
    }
    const openingQuantity = Number(initialQuantity);
    if (!Number.isFinite(openingQuantity) || openingQuantity < 0) {
      toast('error', t('validation.validationError'), t('products.openingQtyNegative'));
      return;
    }

    const payload = {
      name, sku, barcode, categoryId: Number(categoryId),
      purchasePrice: Number(purchasePrice), sellingPrice: Number(sellingPrice),
      reorderLevel: Number(reorderLevel), active: active === 'true',
      // Create only. The backend turns this into quantity on hand and records an
      // OPENING movement; after that quantity moves only via stock movements.
      //
      // The warehouse is sent when there is more than one to choose from.
      // Without it the opening balance is recorded unattributed, and the new
      // product starts life with stock no till can draw on.
      ...(editing
        ? {}
        : {
            initialQuantity: openingQuantity,
            ...(openingWarehouseId ? { warehouseId: openingWarehouseId } : {}),
          }),
    };

    setSaving(true);
    try {
      if (editing) {
        await updateProduct.mutateAsync({ id: String(editing.id), data: payload });
        toast('success', t('products.productUpdated'));
      } else {
        await createProduct.mutateAsync(payload);
        toast('success',
          openingQuantity > 0
            ? t('products.productCreatedWithStock', { count: openingQuantity })
            : t('products.productCreated'));
      }
      setModalOpen(false);
    } catch (err: any) {
      toast('error', t('errors.operationFailed'), err.message || t('errors.tryAgain'));
    } finally {
      setSaving(false);
    }
  };

  const confirmDelete = async () => {
    if (!deleteTarget) return;
    try {
      await deleteProduct.mutateAsync(String(deleteTarget.id));
      toast('success', t('products.productDeleted'));
    } catch {
      toast('error', t('errors.deleteFailed'));
    } finally {
      setDeleteTarget(null);
    }
  };

  const columns: Column<any>[] = [
    { key: 'name', label: t('products.productName'), render: (_, row) => (
      <div className="flex items-center gap-3">
        <div className="w-8 h-8 bg-blue-100 dark:bg-blue-900/30 rounded-lg flex items-center justify-center">
          <Package size={14} className="text-blue-600" />
        </div>
        <div>
          <p className="font-medium text-gray-900 dark:text-gray-100">{String(row.name)}</p>
          <p className="text-xs text-gray-500 font-mono">{String(row.sku)}</p>
        </div>
      </div>
    )},
    { key: 'categoryName', label: t('products.category') },
    { key: 'purchasePrice', label: t('products.costPrice'), render: v => formatLocalizedCurrency(Number(v)) },
    { key: 'sellingPrice', label: t('products.sellingPrice'), render: v => formatLocalizedCurrency(Number(v)) },
    {
      key: 'quantity',
      label: t('products.qtyOnHand'),
      render: (_: unknown, row: Product) => {
        const qty = Number(row.quantity ?? 0);
        const reorder = row.reorderLevel != null ? Number(row.reorderLevel) : null;
        if (qty <= 0) return <Badge variant="danger">{t('products.outOfStock')}</Badge>;
        if (reorder !== null && qty <= reorder) return <Badge variant="warning">{t('products.lowStock')}</Badge>;
        return <Badge variant="success">{t('products.onHandCount', { count: formatNumber(qty) })}</Badge>;
      },
    },
    { key: 'active', label: t('common.status'), render: v => <Badge variant={v ? 'success' : 'default'}>{v ? t('common.active') : t('common.inactive')}</Badge> },
  ];

  if (error) return <ErrorState error={error} retry={refetch} />;

  return (
    <div>
      <PageHeader
        title={t('products.title')}
        subtitle={t('products.productsInCatalogue', { count: products.length })}
        actions={<Button onClick={openCreate} className="gap-2"><Plus size={16} /> {t('products.addProduct')}</Button>}
      />

      <DataTable
        columns={columns}
        data={products}
        loading={isLoading}
        searchable
        searchPlaceholder={t('products.searchProducts')}
        actions={(row) => (
          <div className="flex items-center justify-end gap-1">
            {/* Icon-only buttons need an accessible name; they had none, so a
                screen reader announced them as bare buttons. */}
            <button
              type="button"
              title={t('common.edit')}
              aria-label={t('products.editProductAria', { name: (row as unknown as Product).name ?? t('products.product') })}
              onClick={() => openEdit(row as unknown as Product)}
              className="p-1.5 rounded hover:bg-gray-100 dark:hover:bg-gray-700 text-gray-500 hover:text-blue-600 transition-colors"
            >
              <Edit size={15} />
            </button>
            <button
              type="button"
              title={t('common.delete')}
              aria-label={t('products.deleteProductAria', { name: (row as unknown as Product).name ?? t('products.product') })}
              onClick={() => setDeleteTarget(row as unknown as Product)}
              className="p-1.5 rounded hover:bg-gray-100 dark:hover:bg-gray-700 text-gray-500 hover:text-red-600 transition-colors"
            >
              <Trash2 size={15} />
            </button>
          </div>
        )}
      />

      <Modal open={modalOpen} onClose={() => setModalOpen(false)} title={editing ? t('products.editProduct') : t('products.addNewProduct')} size="lg">
        <form onSubmit={handleSave} className="space-y-4">
          <div className="grid grid-cols-2 gap-4">
            <Input label={t('products.productName')} value={name} onChange={e => setName(e.target.value)} placeholder={t('products.productNamePlaceholder')} required />
            <Input label={t('products.sku')} value={sku} onChange={e => setSku(e.target.value)} placeholder={t('products.skuPlaceholder')} required />
          </div>
          <div className="grid grid-cols-2 gap-4">
            <Select label={t('products.category')} options={[{ value: '', label: t('products.selectCategory') }, ...categories.map((c: any) => ({ value: String(c.id), label: c.name }))]} value={categoryId} onChange={e => setCategoryId(e.target.value)} required />
            <Input label={t('products.barcodeOptional')} value={barcode} onChange={e => setBarcode(e.target.value)} placeholder={t('products.scanBarcode')} />
          </div>
          <div className="grid grid-cols-2 gap-4">
            <Input label={t('products.purchasePriceLabel')} type="number" value={purchasePrice} onChange={e => setPurchasePrice(e.target.value)} required />
            <Input label={t('products.sellingPriceLabel')} type="number" value={sellingPrice} onChange={e => setSellingPrice(e.target.value)} required />
          </div>
          <div className="grid grid-cols-2 gap-4">
            <Input
  label={editing ? t('products.quantityOnHand') : t('products.openingQuantityLabel')}
  type="number"
  min="0"
  step="1"
  value={initialQuantity}
  onChange={e => setInitialQuantity(e.target.value)}
  disabled={!!editing}
  hint={editing
    ? t('products.quantityEditHint')
    : t('products.openingQuantityHint')}
 />
 <Input label={t('products.reorderLevel')} type="number" value={reorderLevel} onChange={e => setReorderLevel(e.target.value)} />
            <Select label={t('common.status')} options={[{ value: 'true', label: t('common.active') }, { value: 'false', label: t('common.inactive') }]} value={active} onChange={e => setActive(e.target.value)} required />
          </div>

          {/*
            Only when there is more than one location. Left out with a single
            warehouse because the backend resolves it, and asking a question
            that has only one answer is noise.
          */}
          {!editing && warehouses.length > 1 && (
            <Select
              label={t('products.openingStockWarehouse')}
              options={[
                { value: '', label: t('products.chooseWarehouse') },
                ...warehouses.map((w) => ({ value: String(w.id), label: w.name })),
              ]}
              value={openingWarehouseId === null ? '' : String(openingWarehouseId)}
              onChange={(e) =>
                setOpeningWarehouseId(e.target.value ? Number(e.target.value) : null)
              }
              hint={t('products.openingWarehouseHint')}
            />
          )}
          
          <div className="flex justify-end gap-3 pt-2">
            <Button type="button" variant="outline" onClick={() => setModalOpen(false)}>{t('common.cancel')}</Button>
            <Button type="submit" disabled={saving}>{saving ? t('common.saving') : t('products.saveProduct')}</Button>
          </div>
        </form>
      </Modal>

      <ConfirmDialog 
        open={!!deleteTarget} 
        onClose={() => setDeleteTarget(null)} 
        onConfirm={confirmDelete} 
        title={t('common.delete')}
        message={t('products.deleteConfirmMessage')}
      />
    </div>
  );
}
