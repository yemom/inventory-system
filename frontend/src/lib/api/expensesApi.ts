import apiClient, { fetchAllPages } from './apiClient';

export interface Expense {
  id: string | number;
  reference?: string;
  category: string;
  amount: number;
  date?: string;
  description?: string;
  status: string;
  createdBy?: string;
  createdAt?: string;
  [key: string]: any;
}

/** Matches the backend CreateExpenseRequest DTO. */
export interface CreateExpenseRequest {
  amount: number;
  category: string;
  description?: string;
  /** ISO date (yyyy-MM-dd) or ISO date-time. */
  transactionDate?: string;
  notes?: string;
}

export const expensesApi = {
  list: async (): Promise<any[]> => {
    return fetchAllPages('/expenses');
  },
  create: async (data: CreateExpenseRequest): Promise<any> => {
    const res = await apiClient.post('/expenses', data);
    return res.data?.data || res.data;
  },
  // Expenses are immutable after creation: no GET /api/v1/expenses/{id} or
  // PUT /api/v1/expenses/{id}. Use approve/reject/delete instead.
  delete: async (id: string | number): Promise<any> => {
    const res = await apiClient.delete(`/expenses/${id}`);
    return res.data;
  },
  approve: async (id: string | number, note?: string): Promise<Expense> => {
    const res = await apiClient.post(`/expenses/${id}/approve`, note ? { note } : {});
    return res.data?.data ?? res.data;
  },
  reject: async (id: string | number, note?: string): Promise<Expense> => {
    const res = await apiClient.post(`/expenses/${id}/reject`, note ? { note } : {});
    return res.data?.data ?? res.data;
  },
};
