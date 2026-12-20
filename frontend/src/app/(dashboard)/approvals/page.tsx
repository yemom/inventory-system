'use client';
import { useLocale } from '@/i18n';
import React, { useCallback, useEffect, useState } from 'react';
import PageHeader from '@/components/ui/PageHeader';
import { Card, CardContent, CardHeader } from '@/components/ui/Card';
import Button from '@/components/ui/Button';
import Badge from '@/components/ui/Badge';
import ErrorState from '@/components/ui/ErrorState';
import { useToast } from '@/components/ui/ToastProvider';
import { useAuth } from '@/lib/auth/AuthProvider';
import {
  approvalsApi,
  ApprovalHistoryItem,
  ApprovalPolicyItem,
  ApprovalRequestItem,
} from '@/lib/api/approvalsApi';
import { formatCurrency, formatDate } from '@/lib/utils';

export default function ApprovalsCenterPage() {
  const { t } = useLocale();
  const { toast } = useToast();
  const { hasPermission } = useAuth();
  const canViewPolicies = hasPermission('SETTINGS_VIEW');
  const canEditPolicies = hasPermission('SYSTEM_SETTINGS_MANAGE');

  const [pending, setPending] = useState<ApprovalRequestItem[]>([]);
  const [policies, setPolicies] = useState<ApprovalPolicyItem[]>([]);
  const [entityFilter, setEntityFilter] = useState<string>('');
  const [selectedHistory, setSelectedHistory] = useState<{
    id: number;
    items: ApprovalHistoryItem[];
  } | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<unknown>(null);
  const [actingId, setActingId] = useState<number | null>(null);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [pendingRes, policyRes] = await Promise.all([
        approvalsApi.listPending(entityFilter || undefined),
        canViewPolicies ? approvalsApi.listPolicies().catch(() => []) : Promise.resolve([]),
      ]);
      setPending(pendingRes.content);
      setPolicies(policyRes);
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, [entityFilter, canViewPolicies]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  const handleDecision = async (item: ApprovalRequestItem, approved: boolean) => {
    setActingId(item.id);
    try {
      await approvalsApi.decideEntity(item.entityType, item.entityId, approved);
      toast('success', approved ? 'Request approved' : 'Request rejected');
      await loadData();
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', msg || 'Approval action failed');
    } finally {
      setActingId(null);
    }
  };

  const handleEscalate = async (item: ApprovalRequestItem) => {
    setActingId(item.id);
    try {
      await approvalsApi.escalate(item.id, 'Escalated for review from Approvals Center');
      toast('success', 'Approval escalated');
      await loadData();
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', msg || 'Failed to escalate');
    } finally {
      setActingId(null);
    }
  };

  const handleHistory = async (id: number) => {
    try {
      const items = await approvalsApi.history(id);
      setSelectedHistory({ id, items });
    } catch {
      toast('error', 'Failed to load approval history');
    }
  };

  const togglePolicyMakerChecker = async (policy: ApprovalPolicyItem) => {
    try {
      const updated = await approvalsApi.upsertPolicy(policy.entityType, {
        makerCheckerEnforced: !policy.makerCheckerEnforced,
      });
      setPolicies((prev) => prev.map((p) => (p.entityType === policy.entityType ? updated : p)));
      toast('success', `Updated policy for ${policy.entityType}`);
    } catch {
      toast('error', 'Failed to update approval policy');
    }
  };

  if (error) return <ErrorState error={error} retry={() => void loadData()} />;

  return (
    <div className="space-y-6">
      <PageHeader
        title={t('navigation.approvalsCenter')}
        subtitle={t('compliance.crossModulePendingApprovalsMaker')}
        actions={
          <div className="flex items-center gap-2">
            <select
              aria-label={t('compliance.filterByEntityType')}
              value={entityFilter}
              onChange={(e) => setEntityFilter(e.target.value)}
              className="rounded-lg border border-gray-300 dark:border-gray-700 bg-white dark:bg-gray-900 px-3 py-1.5 text-sm"
            >
              <option value="">{t('compliance.allEntityTypes')}</option>
              <option value="PURCHASE_ORDER">{t('navigation.purchaseOrders')}</option>
              <option value="RETURN_ORDER">{t('navigation.returns')}</option>
              <option value="EXPENSE">{t('navigation.expenses')}</option>
              <option value="STOCK_MOVEMENT">{t('compliance.stockAdjustments')}</option>
              <option value="SALE_VOID">{t('compliance.saleVoids')}</option>
              <option value="SALE_REFUND">{t('compliance.saleRefunds')}</option>
            </select>
            <Button variant="secondary" onClick={() => void loadData()}>
              {t('accounting.refresh')} </Button>
          </div>
        }
      />

      <Card>
        <CardHeader>
          <h3 className="font-semibold text-gray-800 dark:text-gray-200">
            {t('compliance.pendingQueue')}{pending.length})
          </h3>
        </CardHeader>
        <CardContent>
          {loading ? (
            <p className="text-sm text-gray-500">{t('compliance.loadingApprovalQueue')}</p>
          ) : pending.length === 0 ? (
            <p className="text-sm text-gray-500">{t('compliance.noPendingApprovalRequests')}</p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm text-left">
                <thead>
                  <tr className="border-b border-gray-200 dark:border-gray-700 text-xs uppercase text-gray-500">
                    <th className="py-2 pr-4">{t('accounting.type')}</th>
                    <th className="py-2 pr-4">{t('common.reference')}</th>
                    <th className="py-2 pr-4">{t('common.amount')}</th>
                    <th className="py-2 pr-4">{t('compliance.requestedBy')}</th>
                    <th className="py-2 pr-4">{t('common.status')}</th>
                    <th className="py-2 pr-4">{t('compliance.requested')}</th>
                    <th className="py-2 text-right">{t('common.actions')}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-gray-100 dark:divide-gray-800">
                  {pending.map((item) => (
                    <tr key={item.id}>
                      <td className="py-3 pr-4 font-mono text-xs">{item.entityType}</td>
                      <td className="py-3 pr-4 font-medium">
                        {item.reference || `#${item.entityId}`}
                      </td>
                      <td className="py-3 pr-4">
                        {item.amount != null ? formatCurrency(Number(item.amount)) : '-'}
                      </td>
                      <td className="py-3 pr-4">{item.requestedByUsername || '-'}</td>
                      <td className="py-3 pr-4">
                        <Badge variant={item.escalated ? 'warning' : 'info'}>
                          {item.status} (L{item.currentLevel}/{item.requiredLevels})
                        </Badge>
                      </td>
                      <td className="py-3 pr-4 text-xs text-gray-500">
                        {item.requestedAt ? formatDate(item.requestedAt) : '-'}
                      </td>
                      <td className="py-3 text-right space-x-2 whitespace-nowrap">
                        <Button
                          size="sm"
                          disabled={actingId === item.id}
                          onClick={() => void handleDecision(item, true)}
                        >
                          {t('compliance.approve')} </Button>
                        <Button
                          size="sm"
                          variant="danger"
                          disabled={actingId === item.id}
                          onClick={() => void handleDecision(item, false)}
                        >
                          {t('compliance.reject')} </Button>
                        {!item.escalated && (
                          <Button
                            size="sm"
                            variant="secondary"
                            disabled={actingId === item.id}
                            onClick={() => void handleEscalate(item)}
                          >
                            {t('compliance.escalate')} </Button>
                        )}
                        <Button
                          size="sm"
                          variant="ghost"
                          onClick={() => void handleHistory(item.id)}
                        >
                          {t('compliance.history')} </Button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </CardContent>
      </Card>

      {selectedHistory && (
        <Card>
          <CardHeader>
            <div className="flex items-center justify-between">
              <h3 className="font-semibold text-gray-800 dark:text-gray-200">
                {t('compliance.approvalTrail')}{selectedHistory.id}
              </h3>
              <Button size="sm" variant="ghost" onClick={() => setSelectedHistory(null)}>
                {t('common.close')} </Button>
            </div>
          </CardHeader>
          <CardContent>
            <ul className="space-y-2 text-sm">
              {selectedHistory.items.map((h) => (
                <li key={h.id} className="flex items-center justify-between border-b pb-1.5 dark:border-gray-800">
                  <span>
                    <Badge variant="default">{h.action}</Badge>{' '}
                    <span className="font-medium ml-2">{h.actorUsername}</span>
                    {h.note ? <span className="text-gray-500 ml-2">- {h.note}</span> : null}
                  </span>
                  <span className="text-xs text-gray-500">{formatDate(h.createdAt)}</span>
                </li>
              ))}
            </ul>
          </CardContent>
        </Card>
      )}

      {canViewPolicies && policies.length > 0 && (
        <Card>
          <CardHeader>
            <h3 className="font-semibold text-gray-800 dark:text-gray-200">
              {t('compliance.approvalPolicies')} </h3>
          </CardHeader>
          <CardContent>
            <div className="space-y-2">
              {policies.map((p) => (
                <div
                  key={p.entityType}
                  className="flex items-center justify-between rounded-lg border border-gray-200 dark:border-gray-700 px-4 py-2.5 text-sm"
                >
                  <div>
                    <span className="font-mono font-medium">{p.entityType}</span>
                    <span className="text-xs text-gray-500 ml-3">
                      {t('compliance.permission')} {p.requiredPermission} {t('compliance.levels')} {p.requiredLevels}
                    </span>
                  </div>
                  <div className="flex items-center gap-3">
                    <Badge variant={p.makerCheckerEnforced ? 'success' : 'warning'}>
                      {p.makerCheckerEnforced ? 'Maker-Checker ON' : 'Maker-Checker OFF'}
                    </Badge>
                    {canEditPolicies && (
                      <Button
                        size="sm"
                        variant="secondary"
                        onClick={() => void togglePolicyMakerChecker(p)}
                      >
                        {t('compliance.toggle')} </Button>
                    )}
                  </div>
                </div>
              ))}
            </div>
          </CardContent>
        </Card>
      )}
    </div>
  );
}
