import apiClient from './apiClient';

export interface ApprovalRequestItem {
  id: number;
  entityType: string;
  entityId: string;
  reference: string | null;
  amount: number | null;
  status: string;
  currentLevel: number;
  requiredLevels: number;
  branchId: string | null;
  requestedByUsername: string | null;
  requestedAt: string | null;
  resolvedByUsername: string | null;
  resolvedAt: string | null;
  delegatedToUsername: string | null;
  escalated: boolean;
  escalationReason: string | null;
  notes: string | null;
}

export interface ApprovalHistoryItem {
  id: number;
  level: number;
  action: string;
  actorUsername: string;
  note: string | null;
  correlationId: string | null;
  createdAt: string;
}

export interface ApprovalPolicyItem {
  id: number;
  entityType: string;
  requiredPermission: string;
  thresholdAmount: number | null;
  requiredLevels: number;
  makerCheckerEnforced: boolean;
  active: boolean;
}

export interface ApprovalPageResult {
  content: ApprovalRequestItem[];
  totalElements: number;
  totalPages: number;
}

export const approvalsApi = {
  listPending: async (entityType?: string, page = 0, size = 50): Promise<ApprovalPageResult> => {
    const res = await apiClient.get('/approvals/pending', {
      params: { ...(entityType ? { entityType } : {}), page, size },
    });
    const payload = res.data?.data ?? res.data;
    return {
      content: payload?.content ?? [],
      totalElements: Number(payload?.totalElements ?? 0),
      totalPages: Number(payload?.totalPages ?? 1),
    };
  },

  history: async (id: number): Promise<ApprovalHistoryItem[]> => {
    const res = await apiClient.get(`/approvals/${id}/history`);
    return res.data?.data ?? res.data ?? [];
  },

  delegate: async (id: number, targetUserId: number, note?: string): Promise<ApprovalRequestItem> => {
    const res = await apiClient.post(`/approvals/${id}/delegate`, { targetUserId, note });
    return res.data?.data ?? res.data;
  },

  escalate: async (id: number, reason?: string): Promise<ApprovalRequestItem> => {
    const res = await apiClient.post(`/approvals/${id}/escalate`, { reason });
    return res.data?.data ?? res.data;
  },

  listPolicies: async (): Promise<ApprovalPolicyItem[]> => {
    const res = await apiClient.get('/approvals/policies');
    return res.data?.data ?? res.data ?? [];
  },

  upsertPolicy: async (
    entityType: string,
    payload: Partial<Pick<ApprovalPolicyItem, 'requiredPermission' | 'thresholdAmount' | 'requiredLevels' | 'makerCheckerEnforced' | 'active'>>,
  ): Promise<ApprovalPolicyItem> => {
    const res = await apiClient.put(`/approvals/policies/${encodeURIComponent(entityType)}`, payload);
    return res.data?.data ?? res.data;
  },

  decideEntity: async (entityType: string, entityId: string, approved: boolean, note?: string): Promise<void> => {
    switch (entityType) {
      case 'PURCHASE_ORDER':
        if (approved) {
          await apiClient.post(`/purchases/${entityId}/approve`, { note });
        } else {
          await apiClient.post(`/purchases/${entityId}/reject`, { reason: note });
        }
        return;
      case 'RETURN_ORDER':
        await apiClient.post(`/returns/${entityId}/${approved ? 'approve' : 'reject'}`, { note });
        return;
      case 'EXPENSE':
        await apiClient.post(`/expenses/${entityId}/${approved ? 'approve' : 'reject'}`, { note });
        return;
      case 'STOCK_MOVEMENT':
        await apiClient.post(`/inventory/movements/${entityId}/${approved ? 'approve' : 'reject'}`, { note });
        return;
      case 'SALE_VOID':
        await apiClient.post(`/sales/${entityId}/${approved ? 'void-approve' : 'void-reject'}`, { note });
        return;
      case 'SALE_REFUND':
        await apiClient.post(`/sales/${entityId}/${approved ? 'refund-approve' : 'refund-reject'}`, { note });
        return;
      default:
        throw new Error(`Unsupported approval entity type: ${entityType}`);
    }
  },
};
