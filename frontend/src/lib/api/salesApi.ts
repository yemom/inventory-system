import { z } from 'zod';
import apiClient, { fetchAllPages } from './apiClient';

/**
 * ============================================================
 * SALE ORDERS
 * ============================================================
 *
 * The shape is declared once, as a zod schema, and the TypeScript type is
 * inferred from it. That ordering matters: previously this file hand-wrote an
 * interface that ended in `[key: string]: any`, which made every field optional
 * in practice and unvalidated at runtime. A typo in a field name, or a backend
 * that stopped sending one, produced `undefined` at some render site and a blank
 * cell or a crash — with the type checker silent and no test failing.
 *
 * Validating at the boundary means a contract change is reported once, with the
 * offending payload, instead of as a scattering of blank cells.
 */

/** A named reference: `{ id, name }`, either of which may be absent. */
const refSchema = z
  .object({
    id: z.number().nullable().optional(),
    name: z.string().nullable().optional(),
  })
  .nullable()
  .optional();

export const saleOrderItemSchema = z.object({
  id: z.number().nullable().optional(),
  productId: z.number().nullable().optional(),
  productName: z.string().nullable().optional(),
  productSku: z.string().nullable().optional(),
  quantity: z.number().nullable().optional(),
  unitPrice: z.number().nullable().optional(),
  discount: z.number().nullable().optional(),
  total: z.number().nullable().optional(),
});

export const saleOrderSchema = z.object({
  id: z.union([z.string(), z.number()]),

  // Only one of these is guaranteed. The backend sends `orderNumber` and mirrors
  // it as `reference`; older rows predate the mirror.
  orderNumber: z.string().nullable().optional(),
  reference: z.string().nullable().optional(),

  customerName: z.string().nullable().optional(),
  customerId: z.number().nullable().optional(),

  totalAmount: z.number().nullable().optional(),
  finalAmount: z.number().nullable().optional(),
  // `total` mirrors finalAmount for backward compatibility.
  total: z.number().nullable().optional(),
  discount: z.number().nullable().optional(),
  tax: z.number().nullable().optional(),
  paid: z.number().nullable().optional(),
  amountPaid: z.number().nullable().optional(),
  amountReceived: z.number().nullable().optional(),
  changeAmount: z.number().nullable().optional(),
  subtotal: z.number().nullable().optional(),
  walkIn: z.boolean().optional(),
  currency: z.string().nullable().optional(),
  transactionDate: z.string().nullable().optional(),
  organizationId: z.string().nullable().optional(),
  organizationName: z.string().nullable().optional(),
  branchId: z.string().nullable().optional(),
  branchName: z.string().nullable().optional(),

  status: z.string().nullable().optional(),
  paymentStatus: z.string().nullable().optional(),
  paymentMethod: z.string().nullable().optional(),

  date: z.string().nullable().optional(),
  createdAt: z.string().nullable().optional(),

  /** Who rang it up. Absent on imported or seeded orders. */
  cashier: refSchema,
  /** Where it was rung. Absent when the cashier has no branch recorded. */
  branch: refSchema,
  /**
   * The warehouse the goods left, named on the order.
   *
   * <p>Separate from {@link branch}, which is free text on the user row and is
   * often blank on accounts created before it was recorded. A sale that moved
   * stock always has a warehouse, so this is the one that is actually present —
   * and it is what a "where" column falls back to when the branch is empty.
   */
  warehouseId: z.number().nullable().optional(),
  warehouseName: z.string().nullable().optional(),

  voidStatus: z.string().nullable().optional(),
  refundStatus: z.string().nullable().optional(),

  /**
   * Absent for an order with no lines. Guarded rather than assumed: a sale with
   * no items is a legitimate record, and `.map` over undefined threw.
   */
  items: z.array(saleOrderItemSchema).nullable().optional(),
});

export type SaleOrderItem = z.infer<typeof saleOrderItemSchema>;
export type SaleOrder = z.infer<typeof saleOrderSchema>;

/**
 * Thrown when a response does not match the schema.
 *
 * <p>Its own type so callers can distinguish "the server answered, but not with
 * what we expect" from "the server did not answer" — the two need different
 * copy in the UI.
 */
export class ApiContractError extends Error {
  readonly issues: string[];

  constructor(message: string, issues: string[]) {
    super(message);
    this.name = 'ApiContractError';
    this.issues = issues;
  }
}

/**
 * Validates a response, throwing {@link ApiContractError} on mismatch.
 *
 * <p>Deliberately strict about `id` and lenient about the rest: an id is the one
 * field with no sensible fallback — without it the row cannot be keyed or
 * fetched. Everything else degrades to an em dash in the UI, which is a better
 * outcome than refusing to render a whole list because one optional field moved.
 */
function parseOrThrow<T>(schema: z.ZodType<T>, data: unknown, what: string): T {
  const result = schema.safeParse(data);
  if (!result.success) {
    const issues = result.error.issues.map(
      (i) => `${i.path.join('.') || '(root)'}: ${i.message}`,
    );
    throw new ApiContractError(
      `The ${what} response did not match the expected shape`,
      issues,
    );
  }
  return result.data;
}

/** One page of orders, with the totals the server counted. */
export interface SaleOrderPage {
  content: SaleOrder[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

const stringOrNumberId = z
  .union([z.string(), z.number()])
  .transform((value) => String(value))
  .nullable()
  .optional();

/** Backend-resolved POS context. The browser renders these values; it never chooses them. */
export const posContextSchema = z.object({
  organization: z.object({ id: stringOrNumberId, name: z.string().nullable().optional() }).nullable().optional(),
  branch: z.object({ id: stringOrNumberId, name: z.string().nullable().optional() }).nullable().optional(),
  warehouse: z.object({ id: stringOrNumberId, name: z.string().nullable().optional() }).nullable().optional(),
  cashier: z.object({
    id: z.number().nullable().optional(),
    username: z.string().nullable().optional(),
    name: z.string().nullable().optional(),
    email: z.string().nullable().optional(),
  }).nullable().optional(),
  permissions: z.array(z.string()).optional(),
  canSell: z.boolean().optional(),
  canDiscount: z.boolean().optional(),
  currency: z.string().nullable().optional(),
  taxRate: z.number().nullable().optional(),
  taxEnabled: z.boolean().optional(),
  paymentMethods: z.array(z.string()).optional(),
  walkInCustomerName: z.string().nullable().optional(),
  config: z.object({
    customerOptional: z.boolean().optional(),
    serverResolvedBranchAndWarehouse: z.boolean().optional(),
    maxDiscountPercent: z.number().nullable().optional(),
  }).nullable().optional(),
});

export type PosContext = z.infer<typeof posContextSchema>;
export const salesApi = {
  list: async (): Promise<SaleOrder[]> => {
    const orders = await fetchAllPages<unknown>('/sales');
    return orders.map((order) => parseOrThrow(saleOrderSchema, order, 'sale order list'));
  },

  /**
   * One page of orders.
   *
   * <p>Used where only the newest slice is on screen — a dashboard table, say.
   * `list` walks every page to build a total count, which is the right answer
   * for a report and the wrong cost for a screen showing 10 rows.
   *
   * <p>The page is validated the same way `list` is, so a shape change shows up
   * here rather than as an undefined field in a table cell.
   */
  page: async (params: {
    page?: number; size?: number; sort?: string; search?: string;
    status?: string; paymentStatus?: string; from?: string; to?: string;
  } = {}): Promise<SaleOrderPage> => {
    const res = await apiClient.get('/sales', { params });
    const data = res.data?.data ?? res.data;
    const page: {
      content?: unknown[];
      totalElements?: number;
      totalPages?: number;
      number?: number;
      size?: number;
    } = data ?? {};
    return {
      content: (page.content ?? []).map((order: unknown) =>
        parseOrThrow(saleOrderSchema, order, 'sale order page'),
      ),
      totalElements: page.totalElements ?? 0,
      totalPages: page.totalPages ?? 0,
      number: page.number ?? 0,
      size: page.size ?? (params.size ?? 20),
    };
  },

  get: async (id: string | number): Promise<SaleOrder> => {
    const res = await apiClient.get(`/sales/${id}`);
    return parseOrThrow(saleOrderSchema, res.data?.data ?? res.data, 'sale order');
  },

  /** Backend-owned POS context: organization, branch, warehouse, cashier, tax and permissions. */
  posContext: async (): Promise<PosContext> => {
    const res = await apiClient.get('/sales/pos-context');
    return parseOrThrow(posContextSchema, res.data?.data ?? res.data, 'POS context');
  },

  create: async (data: unknown): Promise<SaleOrder> => {
    const res = await apiClient.post('/sales', data);
    return parseOrThrow(saleOrderSchema, res.data?.data ?? res.data, 'created sale order');
  },

  report: async (params?: {
    from?: string; to?: string; customerId?: number; productId?: number;
    sellerId?: number; paymentMethod?: string; status?: string;
  }): Promise<{ summary: any; sales: any[] }> => {
    const res = await apiClient.get('/reports/sales', { params });
    const data = res.data?.data ?? res.data;
    return { summary: data?.summary ?? {}, sales: data?.sales ?? [] };
  },

  update: async (id: string | number, data: unknown): Promise<SaleOrder> => {
    const res = await apiClient.put(`/sales/${id}`, data);
    return parseOrThrow(saleOrderSchema, res.data?.data ?? res.data, 'updated sale order');
  },

  delete: async (id: string | number): Promise<void> => {
    await apiClient.delete(`/sales/${id}`);
  },
};
