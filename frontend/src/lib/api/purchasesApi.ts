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
  receive: async (id: string | number): Promise<any> => {
    const res = await apiClient.post(`/purchases/${id}/receive`);
    return res.data?.data || res.data;
  },
  cancel: async (id: string | number, reason?: string): Promise<any> => {
    const res = await apiClient.post(`/purchases/${id}/cancel`, { reason });
    return res.data?.data || res.data;
  },
  update: async (id: string | number, data: any): Promise<any> => {
    const res = await apiClient.put(`/purchases/${id}`, data);
    return res.data?.data || res.data;
  },
};
