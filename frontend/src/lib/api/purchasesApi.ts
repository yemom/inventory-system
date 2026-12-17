import apiClient, { fetchAllPages } from './apiClient';

export interface PurchaseOrder {
  id: string | number;
  orderNumber?: string;
  reference?: string;
  supplierName: string;
  totalAmount?: number;
  total?: number;
  status: string;
  paymentStatus?: string;
  amountPaid?: number;
  paid?: number;
  date?: string;
  createdAt?: string;
  [key: string]: any;
}

export const purchasesApi = {
  list: async (): Promise<any[]> => {
    return fetchAllPages('/purchases');
  },
  get: async (id: string | number): Promise<any> => {
    const res = await apiClient.get(`/purchases/${id}`);
    return res.data?.data || res.data;
  },
  create: async (data: any): Promise<any> => {
    const res = await apiClient.post('/purchases', data);
    return res.data?.data || res.data;
  },
  approve: async (id: string | number, note?: string): Promise<any> => {
    const res = await apiClient.post(`/purchases/${id}/approve`, { note });
    return res.data?.data || res.data;
  },
  reject: async (id: string | number, reason?: string): Promise<any> => {
    const res = await apiClient.post(`/purchases/${id}/reject`, { reason });
    return res.data?.data || res.data;
  },
  receive: async (id: string | number, idempotencyKey?: string): Promise<any> => {
    const res = await apiClient.post(`/purchases/${id}/receive`, undefined, {
      headers: idempotencyKey ? { 'X-Idempotency-Key': idempotencyKey } : undefined,
    });
    return res.data?.data || res.data;
  },
  receivePartial: async (
    id: string | number,
    quantitiesByLineId: Record<string, number>,
    idempotencyKey?: string,
  ): Promise<any> => {
    const res = await apiClient.post(`/purchases/${id}/receive-partial`, quantitiesByLineId, {
      headers: idempotencyKey ? { 'X-Idempotency-Key': idempotencyKey } : undefined,
    });
    return res.data?.data || res.data;
  },
  cancel: async (id: string | number, reason?: string): Promise<any> => {
    const res = await apiClient.post(`/purchases/${id}/cancel`, { reason });
    return res.data?.data || res.data;
  },

  // Purchase orders are immutable after creation: no PUT /api/v1/purchases/{id}.
  // Use approve / receive / receive-partial / cancel instead.

};
