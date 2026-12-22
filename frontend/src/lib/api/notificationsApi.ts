import apiClient from '@/lib/api/apiClient';
import type { ApiResponse } from '@/lib/api/response';

export interface NotificationItem {
  id: string;
  category:
    | 'APPROVAL'
    | 'INVENTORY'
    | 'FINANCE'
    | 'SALES'
    | 'PURCHASES'
    | 'HR'
    | 'PAYROLL'
    | 'MANUFACTURING'
    | string;
  severity: 'CRITICAL' | 'WARNING' | 'INFO' | string;
  title: string;
  message: string;
  titleKey?: string;
  messageKey?: string;
  params?: Record<string, string | number>;
  href: string;
  count?: number;
  createdAt?: string | null;
}

export interface NotificationFeed {
  totalCount: number;
  role: string;
  generatedAt: string;
  items: NotificationItem[];
}

export const notificationsApi = {
  list: async (): Promise<NotificationFeed> => {
    const { data } = await apiClient.get<ApiResponse<NotificationFeed>>('/notifications');
    return (
      data?.data ?? {
        totalCount: 0,
        role: '',
        generatedAt: new Date().toISOString(),
        items: [],
      }
    );
  },
};
