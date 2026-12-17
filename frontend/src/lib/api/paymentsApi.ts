import apiClient, { fetchAllPages } from './apiClient';

export interface Payment {
  id: string | number;
  reference?: string;
  orderReference?: string;
  /**
   * IN or OUT. The previous field was called `type` and held the strings
   * "received" and "made"; the backend now uses a direction, because "type"
   * also meant the payment channel on the same object and one field cannot be
   * both.
   */
  direction?: string;
  /** The channel: CASH, BANK, MOBILE. */
  paymentMethod?: string;
  /** INVOICE, SUPPLIER or CUSTOMER. */
  partyType?: string;
  status?: string;
  amount?: number;
  transactionDate?: string;
  notes?: string;
  externalReference?: string;
  [key: string]: any;
}

/**
 * Money in and money out.
 *
 * <p>Payments are recorded against a document — a sale order or a purchase
 * order — rather than posted as a free-standing row with an amount and a party
 * typed in by the caller. That is the change that makes "cash received" mean
 * something: the amount paid on a sale is now derived from the payment ledger
 * rather than from a field a client was free to set, so an unpaid invoice can
 * no longer be filed as collected income.
 *
 * <p>The practical consequence for callers: there is no generic "create a
 * payment" any more. Pick the document, and the server decides direction, party,
 * status and the resulting balance.
 */
export const paymentsApi = {
  /**
   * Every payment, following pagination to the end.
   *
   * <p>All pages, deliberately. A payment list truncated at the first page
   * would make a ledger that silently disagrees with the reports behind it.
   */
  list: async (params: Record<string, unknown> = {}): Promise<any[]> => {
    // fetchAllPages adds page/size itself; nesting the caller's filters one
    // level down produced `params[from]=...` and silently dropped them.
    return fetchAllPages('/payments', params);
  },

  /** Money received from a customer against a sale order. */
  recordForSale: async (
    saleOrderId: string | number,
    data: { amount: number; method?: string; reference?: string; notes?: string },
  ): Promise<any> => {
    const res = await apiClient.post(`/payments/sales/${saleOrderId}`, data);
    return res.data?.data ?? res.data;
  },

  /** Money paid to a supplier against a purchase order. */
  recordForPurchase: async (
    purchaseOrderId: string | number,
    data: { amount: number; method?: string; reference?: string; notes?: string },
  ): Promise<any> => {
    const res = await apiClient.post(`/payments/purchases/${purchaseOrderId}`, data);
    return res.data?.data ?? res.data;
  },

  /**
   * A refund paid back to a customer.
   *
   * <p>Separate from a collection because it is money leaving because a sale
   * was undone, which is a different event from money arriving.
   */
  refund: async (data: {
    saleOrderId?: string | number;
    amount: number;
    method?: string;
    notes?: string;
  }): Promise<any> => {
    const res = await apiClient.post('/payments/refunds', data);
    return res.data?.data ?? res.data;
  },

  // ---------------------------------------------------------------------
  // Chapa sandbox payments (real Chapa hosted checkout; server-verified)
  // ---------------------------------------------------------------------

  /** Whether Chapa is enabled; never exposes secrets. */
  chapaStatus: async (): Promise<ChapaStatus> => {
    const res = await apiClient.get('/payments/chapa/status');
    return res.data?.data ?? res.data;
  },

  /**
   * Initialize a Chapa transaction. Requires PAYMENT_CREATE. Returns the real
   * Chapa checkout_url; nothing is marked completed. Amount/currency/tenant/
   * outstanding are re-validated server-side; we never trust the browser.
   */
  chapaInitialize: async (data: ChapaInitializeRequest): Promise<ChapaInitializationResult> => {
    const res = await apiClient.post('/payments/chapa/initialize', data);
    return res.data?.data ?? res.data;
  },

  /**
   * Server-side verification for the return page. Requires PAYMENT_READ.
   * Never passes a query-string status; only the transaction reference.
   */
  chapaVerify: async (txRef: string): Promise<ChapaVerificationResult> => {
    const res = await apiClient.get(`/payments/chapa/verify/${encodeURIComponent(txRef)}`);
    return res.data?.data ?? res.data;
  },

  /** Gateway refunds for a verified Chapa payment (requires existing refund approval). */
  chapaRefund: async (data: {
    txRef: string;
    amount: number;
    reason?: string;
    idempotencyKey: string;
  }): Promise<ChapaRefundResult> => {
    const res = await apiClient.post('/payments/chapa/refunds', data);
    return res.data?.data ?? res.data;
  },

  chapaRefundStatus: async (id: number): Promise<ChapaRefundResult> => {
    const res = await apiClient.get(`/payments/chapa/refunds/${id}`);
    return res.data?.data ?? res.data;
  },

  /** Reconcile a gateway refund with Chapa's verification endpoint. */
  chapaRefundVerify: async (id: number): Promise<ChapaRefundResult> => {
    const res = await apiClient.post(`/payments/chapa/refunds/${id}/verify`);
    return res.data?.data ?? res.data;
  },

  /** Completed Chapa payments for a sale (refund selection). */
  chapaTransactionsForSale: async (saleOrderId: string | number): Promise<ChapaTransactionStatusView[]> => {
    const res = await apiClient.get(`/payments/chapa/transactions/by-sale/${saleOrderId}`);
    return res.data?.data ?? res.data;
  },
  /** Read-only transaction status. Requires PAYMENT_READ. */
  chapaTransaction: async (txRef: string): Promise<ChapaTransactionStatusView> => {
    const res = await apiClient.get(`/payments/chapa/transactions/${encodeURIComponent(txRef)}`);
    return res.data?.data ?? res.data;
  },

  /** Reconcile and cancel a pending Chapa checkout if confirmed unsuccessful/uninitialized. */
  chapaCancel: async (txRef: string): Promise<ChapaVerificationResult> => {
    const res = await apiClient.post(`/payments/chapa/cancel/${encodeURIComponent(txRef)}`);
    return res.data?.data ?? res.data;
  },

  /** Reconcile an ambiguous or pending Chapa transaction against Chapa verify API. */
  chapaReconcile: async (txRef: string): Promise<ChapaVerificationResult> => {
    const res = await apiClient.post(`/payments/chapa/reconcile/${encodeURIComponent(txRef)}`);
    return res.data?.data ?? res.data;
  },
};

export interface ChapaStatus {
  enabled: boolean;
  mode: string;
  currency: string;
}

export interface ChapaInitializeRequest {
  saleOrderId: string | number;
  amount: number;
  currency?: string;
  customerEmail?: string;
  firstName?: string;
  lastName?: string;
  phoneNumber?: string;
  idempotencyKey?: string;
}

export interface ChapaInitializationResult {
  txRef: string;
  checkoutUrl: string;
  saleOrderId: string;
  status: string;
  amount: string;
  currency: string;
  duplicate?: boolean;
  reservationExpiresAt?: string | null;
}

export interface ChapaVerificationResult {
  txRef: string;
  status: 'PENDING' | 'COMPLETED' | 'FAILED' | 'CANCELLED' | 'EXPIRED' | 'UNKNOWN';
  verified: boolean;
  alreadyProcessed: boolean;
  amount?: number;
  currency?: string;
  paymentId?: number | null;
  saleOrderId?: number | null;
  saleAmountPaid?: number | null;
  saleOutstanding?: number | null;
  salePaymentStatus?: string | null;
  message?: string;
  reconciliationRequired?: boolean;
  reconciliationNote?: string | null;
}

export interface ChapaTransactionStatusView {
  txRef: string;
  status: string;
  saleOrderId?: number | null;
  saleOrderNumber?: string | null;
  amount?: number;
  currency?: string;
  checkoutCreated?: boolean;
  paymentId?: number | null;
  webhookStatus?: string | null;
  reservationExpiresAt?: string | null;
  reconciliationRequired?: boolean;
  reconciliationNote?: string | null;
}

export interface ChapaRefundResult {
  id: number;
  txRef: string;
  status: 'REQUESTED' | 'INITIATED' | 'COMPLETED' | 'FAILED' | 'REVERSED' | 'AMBIGUOUS';
  amount?: number;
  currency?: string;
  chapaRefundId?: string | null;
  refundPaymentId?: number | null;
  alreadyProcessed?: boolean;
  message?: string;
}

export default paymentsApi;