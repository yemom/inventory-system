import apiClient, { fetchAllPages } from './apiClient';

/**
 * Stock movement types.
 *
 * The backend records the reason as well as the direction — a purchase receipt
 * and a sales return are both stock coming in, but they mean different things to
 * a reader — so this is the full set from {@code StockMovement.TYPE_*}, not the
 * four directions. Typing it as the four directions meant every one of the
 * others was a type error the moment a screen tried to render it.
 */
export type StockMovementType =
  | 'OPENING'
  | 'IN'
  | 'PURCHASE_RECEIPT'
  | 'SALE'
  | 'OUT'
  | 'TRANSFER_OUT'
  | 'TRANSFER_IN'
  | 'TRANSFER'
  | 'SALES_RETURN'
  | 'PURCHASE_RETURN'
  | 'DAMAGE'
  | 'EXPIRY'
  | 'LOSS'
  | 'ADJUSTMENT'
  | 'STOCK_COUNT';

/** Types a user is allowed to create through the manual movement endpoints. */
export type CreateStockMovementType =
  | 'IN'
  | 'OUT'
  | 'ADJUSTMENT'
  | 'STOCK_COUNT'
  | 'DAMAGE'
  | 'EXPIRY'
  | 'LOSS';

export interface StockMovement {
  id: number;

  productId: number;

  productName?: string;

  productSku?: string;

  warehouseId?: number;

  warehouseName?: string;

  /** Destination leg of an atomic warehouse transfer. */
  destinationWarehouseId?: number;

  destinationWarehouseName?: string;

  type: StockMovementType | string;

  /** Signed: positive receives stock, negative issues it. */
  quantity: number;

  direction?: string;

  reference?: string;

  /** Business reason, kept distinct from free-text notes by the backend. */
  reason?: string;

  unitCost?: number;

  notes?: string;

  status?: 'PENDING' | 'APPROVED' | 'REJECTED' | string;

  approvedBy?: string;

  approvedAt?: string;

  reviewNote?: string;

  createdBy?: string;

  createdAt?: string;

  date?: string;
}

/**
 * Mirrors `com.inventory.backend.dto.CreateStockMovementRequest` in full.
 *
 * `warehouseId` is optional only when the business has exactly one active
 * warehouse. `destinationWarehouseId` is required by `/movements/transfer`.
 * `reason` is reported separately from `notes` because a large adjustment with
 * no business reason is an anomaly signal on the backend.
 */
export interface CreateStockMovementRequest {
  productId: number;
  warehouseId?: number;
  destinationWarehouseId?: number;
  type: CreateStockMovementType | 'TRANSFER' | 'RECEIPT' | 'RECEIVE' | 'ISSUE';
  quantity: number;
  reference?: string;
  reason?: string;
  notes?: string;
}

export interface AdjustStockInput {
  productId: number;
  warehouseId: number;
  qty: number;
  note: string;
  reason?: string;
  reference?: string;
}

/** True when both legs of a warehouse transfer are present in the ledger. */
function isTransferLeg(movement: StockMovement): boolean {
  const type = String(movement.type ?? '').toUpperCase();
  return type === 'TRANSFER_OUT' || type === 'TRANSFER_IN' || type === 'TRANSFER';
}

export const inventoryApi = {
  listProducts: async (): Promise<any[]> => {
    return fetchAllPages('/products');
  },

  listMovements: async (): Promise<StockMovement[]> => {
    return fetchAllPages<StockMovement>('/inventory/movements');
  },

  getLowStock: async (): Promise<any[]> => {
    const products = await fetchAllPages('/products');

    return products.filter(
      (product: any) =>
        product.active &&
        product.quantity !== undefined &&
        product.reorderLevel !== undefined &&
        product.quantity <=
        product.reorderLevel,
    );
  },

  /**
   * A real transfer writes two ledger rows (`TRANSFER_OUT`, `TRANSFER_IN`).
   * Client-side filtering for the old one-legged `TRANSFER` type is retained
   * only so historical records remain visible.
   */
  listTransfers: async (): Promise<StockMovement[]> => {
    const movements = await fetchAllPages<StockMovement>('/inventory/movements');
    return movements.filter(isTransferLeg);
  },

  /**
   * Records an adjustment/count against an explicit warehouse.
   *
   * The backend refuses a warehouse-less movement whenever more than one
   * active warehouse exists (409 `WAREHOUSE_REQUIRED`), so the form must
   * always send the selected warehouse rather than relying on a default.
   */
  adjust: async (input: AdjustStockInput): Promise<StockMovement> => {
    const response = await apiClient.post('/inventory/movements', {
      productId: input.productId,
      warehouseId: input.warehouseId,
      type: 'ADJUSTMENT',
      quantity: input.qty,
      reference: input.reference,
      reason: input.reason ?? input.note,
      notes: input.note,
    });

    return response.data?.data;
  },

  recordMovement: async (
    data: CreateStockMovementRequest,
  ): Promise<StockMovement> => {
    const response = await apiClient.post('/inventory/movements', data);
    return response.data?.data;
  },

  /**
   * Atomic source -> destination transfer.
   *
   * Posting a `TRANSFER` through `/movements` credits the destination without
   * debiting the source, which invents stock. The backend's `/transfer`
   * endpoint writes both ledger legs in one transaction.
   */
  transfer: async (
    data: CreateStockMovementRequest,
  ): Promise<StockMovement[]> => {
    const response = await apiClient.post('/inventory/movements/transfer', data);
    const payload = response.data?.data ?? response.data;
    return Array.isArray(payload) ? payload : [];
  },
};
