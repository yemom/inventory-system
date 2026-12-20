"use client";
import { useLocale } from '@/i18n';

import React, { useState } from "react";

import PageHeader from "@/components/ui/PageHeader";
import DataTable, { Column } from "@/components/ui/DataTable";
import Badge from "@/components/ui/Badge";
import Button from "@/components/ui/Button";
import Modal from "@/components/ui/Modal";
import Input from "@/components/ui/Input";
import Select from "@/components/ui/Select";
import ErrorState from "@/components/ui/ErrorState";

import { useTransfers, useInventory } from "@/hooks/useInventory";

import { useWarehouses } from "@/hooks/useWarehouses";

import { useToast } from "@/components/ui/ToastProvider";

import { formatDate } from "@/lib/utils";

import { Plus } from "lucide-react";

import { inventoryApi } from "@/lib/api/inventoryApi";
import { extractErrorMessage } from "@/lib/api/response";

import { useQueryClient } from "@tanstack/react-query";

const statusVariant: Record<string, "success" | "info" | "default" | "danger"> =
  {
    completed: "success",
    in_transit: "info",
    draft: "default",
    cancelled: "danger",

    COMPLETED: "success",
    IN_TRANSIT: "info",
    DRAFT: "default",
    CANCELLED: "danger",
  };

interface TransferForm {
  from: string;
  to: string;
  productId: string;
  qty: string;
}

export default function TransfersPage() {
  const { t } = useLocale();
  const { data: transfers = [], isLoading, error, refetch } = useTransfers();

  const { data: products = [] } = useInventory();

  const {
    data: warehouses = [],
    isLoading: loadingWarehouses,
    error: warehousesError,
    refetch: refetchWarehouses,
  } = useWarehouses();

  const { toast } = useToast();

  const queryClient = useQueryClient();

  const [modalOpen, setModalOpen] = useState(false);

  const [submitting, setSubmitting] = useState(false);

  const [form, setForm] = useState<TransferForm>({
    from: "",
    to: "",
    productId: "",
    qty: "",
  });

  const warehouseOptions = warehouses.map((warehouse) => ({
    value: String(warehouse.id),
    label: warehouse.name,
  }));

  const productOptions = products.map((product: any) => ({
    value: String(product.id),
    label: `${product.name} (${product.quantity ?? 0} available)`,
  }));

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();

    if (!form.from || !form.to || !form.productId || !form.qty) {
      toast(
        "warning",
        "Missing information",
        "Please fill in all transfer fields.",
      );

      return;
    }

    if (form.from === form.to) {
      toast(
        "warning",
        "Invalid transfer",
        "Source and destination warehouses must be different.",
      );

      return;
    }

    const quantity = Number(form.qty);

    if (!Number.isInteger(quantity) || quantity <= 0) {
      toast(
        "warning",
        "Invalid quantity",
        "Quantity must be a positive whole number.",
      );

      return;
    }

    const product = products.find(
      (item: any) => String(item.id) === String(form.productId),
    );

    if (!product) {
      toast("error", "Product not found", "Please select a valid product.");

      return;
    }

    const availableQuantity = Number(product.quantity ?? 0);

    if (quantity > availableQuantity) {
      toast(
        "warning",
        "Insufficient stock",
        `Only ${availableQuantity} units are available.`,
      );

      return;
    }

    const destinationWarehouse = warehouses.find(
      (warehouse) => String(warehouse.id) === String(form.to),
    );

    if (!destinationWarehouse) {
      toast(
        "error",
        "Warehouse not found",
        "Please select a valid destination warehouse.",
      );

      return;
    }

    setSubmitting(true);

    try {
      const sourceWarehouse = warehouses.find(
        (warehouse) => String(warehouse.id) === String(form.from),
      );

      if (!sourceWarehouse) {
        toast(
          "error",
          "Warehouse not found",
          "Please select a valid source warehouse.",
        );
        return;
      }

      const reference = `TR-${Date.now()}`;

      /*
       * POST /movements would create a single +quantity row at the destination
       * and never debit the source — it invents stock. The backend already
       * exposes /movements/transfer, which writes both ledger legs (and both
       * warehouse balances) atomically in one transaction.
       */
      const legs = await inventoryApi.transfer({
        productId: Number(form.productId),
        warehouseId: Number(sourceWarehouse.id),
        destinationWarehouseId: Number(destinationWarehouse.id),
        type: "TRANSFER",
        quantity,
        reference,
        reason: `Stock transfer from ${sourceWarehouse.name} to ${destinationWarehouse.name}`,
        notes: `Transfer requested from the transfers page.`,
      });

      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ["transfers"] }),
        queryClient.invalidateQueries({ queryKey: ["stock-movements"] }),
        queryClient.invalidateQueries({ queryKey: ["inventory"] }),
        queryClient.invalidateQueries({ queryKey: ["products"] }),
        queryClient.invalidateQueries({ queryKey: ["low-stock"] }),
      ]);

      toast(
        "success",
        "Transfer completed",
        `${quantity} unit(s) of ${product.name} moved from ${sourceWarehouse.name} to ${destinationWarehouse.name} (${legs.length} ledger entries).`,
      );

      setModalOpen(false);

      setForm({
        from: "",
        to: "",
        productId: "",
        qty: "",
      });
    } catch (error) {
      // A 409 here is a real business conflict (branch/warehouse rules, or a
      // duplicate reference) — show the backend's message, never a success.
      toast(
        "error",
        "Transfer failed",
        extractErrorMessage(error, "Unable to complete the transfer."),
      );
    } finally {
      setSubmitting(false);
    }
  };

  const columns: Column<any>[] = [
    {
      key: "reference",
      label: t('common.reference'),

      render: (value) => (
        <span className="font-mono text-xs text-blue-600">
          {String(value || "—")}
        </span>
      ),
    },

    {
      key: "date",
      label: t('accounting.date'),

      render: (_, row) => formatDate(String(row.date || row.createdAt || "")),
    },

    {
      key: "warehouseName",
      label: t('inventory.warehouse'),

      render: (value) => String(value || "—"),
    },

    {
      key: "productName",
      label: t('CRM.product'),

      render: (value) => String(value || "—"),
    },

    {
      key: "quantity",
      label: t('common.quantity'),

      render: (value) => String(value ?? "0"),
    },

    {
      key: "type",
      label: t('accounting.type'),

      render: (value) => {
        const type = String(value || "TRANSFER");

        return <Badge variant="info">{type}</Badge>;
      },
    },

    {
      key: "status",
      label: t('common.status'),

      render: (value) => {
        const status = String(value || "completed");

        return (
          <Badge variant={statusVariant[status] ?? "default"}>
            {status.replace("_", " ")}
          </Badge>
        );
      },
    },
  ];

  if (error || warehousesError) {
    return (
      <ErrorState
        error={error ?? warehousesError}
        retry={() => {
          void refetch();
          void refetchWarehouses();
        }}
      />
    );
  }

  return (
    <div>
      <PageHeader
        title={t('navigation.transfers')}
        subtitle={t('inventory.recordStockTransfersBetweenWarehouses')}
        actions={
          <Button onClick={() => setModalOpen(true)}>
            <Plus size={16} />
            {t('inventory.newTransfer')} </Button>
        }
      />

      <DataTable
        columns={columns}
        data={transfers}
        loading={isLoading}
        searchable
      />

      <Modal
        open={modalOpen}
        onClose={() => !submitting && setModalOpen(false)}
        title={t('inventory.newStockTransfer')}
      >
        <form onSubmit={handleSubmit} className="space-y-4">
          {warehouseOptions.length < 2 && (
            <p className="text-sm text-amber-600 dark:text-amber-400">
              {loadingWarehouses
                ? "Loading warehouses…"
                : "Add at least two warehouses before creating a transfer."}
            </p>
          )}

          <Select
            label={t('inventory.fromWarehouse')}
            options={warehouseOptions}
            placeholder={t('inventory.selectSourceWarehouse')}
            value={form.from}
            onChange={(event) =>
              setForm((current) => ({
                ...current,
                from: event.target.value,
              }))
            }
          />

          <Select
            label={t('inventory.toWarehouse')}
            options={warehouseOptions}
            placeholder={t('inventory.selectDestinationWarehouse')}
            value={form.to}
            onChange={(event) =>
              setForm((current) => ({
                ...current,
                to: event.target.value,
              }))
            }
          />

          <Select
            label={t('CRM.product')}
            options={productOptions}
            placeholder={t('CRM.selectProduct')}
            value={form.productId}
            onChange={(event) =>
              setForm((current) => ({
                ...current,
                productId: event.target.value,
              }))
            }
          />

          <Input
            label={t('common.quantity')}
            type="number"
            min="1"
            step="1"
            value={form.qty}
            onChange={(event) =>
              setForm((current) => ({
                ...current,
                qty: event.target.value,
              }))
            }
          />

          <div className="flex justify-end gap-3">
            <Button
              type="button"
              variant="outline"
              onClick={() => setModalOpen(false)}
              disabled={submitting}
            >
              {t('common.cancel')} </Button>

            <Button
              type="submit"
              loading={submitting}
              disabled={submitting || warehouseOptions.length < 2}
            >
              {t('inventory.createTransfer')} </Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
