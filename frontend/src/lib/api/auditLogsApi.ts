import apiClient, { fetchAllPages } from './apiClient';

export interface AuditLog {
  id: string | number;
  userId?: string | number;
  username: string;
  action: string;
  entityType: string;
  entityId: string;
  previousValue?: string;
  newValue?: string;
  details?: string;
  branchId?: string;
  correlationId?: string;
  outcome?: string;
  ipAddress?: string;
  timestamp?: string;
  createdAt?: string;
  [key: string]: unknown;
}

export interface AuditLogFilterParams {
  action?: string;
  entityType?: string;
}

export const auditLogsApi = {
  list: async (params?: AuditLogFilterParams): Promise<AuditLog[]> => {
    const query: Record<string, string> = {};
    if (params?.action) query.action = params.action;
    if (params?.entityType) query.entityType = params.entityType;
    return fetchAllPages<AuditLog>('/audit-logs', query);
  },
  get: async (id: string | number): Promise<AuditLog> => {
    const res = await apiClient.get(`/audit-logs/${id}`);
    return res.data?.data || res.data;
  }
};
