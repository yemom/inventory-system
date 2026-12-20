'use client';
import { useLocale } from '@/i18n';
import React from 'react';
import PageHeader from '@/components/ui/PageHeader';
import DataTable, { Column } from '@/components/ui/DataTable';
import Badge from '@/components/ui/Badge';
import ErrorState from '@/components/ui/ErrorState';
import { useAuditLogs } from '@/hooks/useUsers';
import { formatDate } from '@/lib/utils';

export default function AuditLogsPage() {
  const { t } = useLocale();
  const { data: logs = [], isLoading, error, refetch } = useAuditLogs();

  const actionColors: Record<string, 'success' | 'info' | 'warning' | 'danger' | 'default'> = {
    CREATE: 'success', UPDATE: 'info', DELETE: 'danger', LOGIN: 'default', APPROVE: 'warning',
  };

  const columns: Column<Record<string, unknown>>[] = [
    { key: 'timestamp', label: t('compliance.timestamp'), render: v => formatDate(String(v ?? '')) },
    { key: 'username', label: t('compliance.user'), render: v => <span className="font-medium">{String(v ?? 'system')}</span> },
    { key: 'action', label: t('accounting.action'), render: v => <Badge variant={actionColors[String(v)] ?? 'default'}>{String(v)}</Badge> },
    {
      key: 'entityType',
      label: t('compliance.entity'),
      render: (v, row) => (
        <span className="font-mono text-xs">
          {String(v ?? row.resource ?? '-')} {row.entityId || row.resourceId ? `#${row.entityId ?? row.resourceId}` : ''}
        </span>
      ),
    },
    {
      key: 'newValue',
      label: t('compliance.changeDetails'),
      render: (v, row) => {
        const prev = row.previousValue ? `From: ${String(row.previousValue)} -> ` : '';
        const next = String(v ?? row.details ?? '');
        return prev || next ? (
          <span className="text-xs text-gray-600 dark:text-gray-500">{prev}{next}</span>
        ) : '-';
      },
    },
    { key: 'branchId', label: t('navigation.branch'), render: v => <span className="text-xs text-gray-500">{v ? String(v) : 'Org-wide'}</span> },
    { key: 'outcome', label: t('compliance.outcome'), render: v => <Badge variant={String(v) === 'FAILURE' ? 'danger' : 'success'}>{String(v ?? 'SUCCESS')}</Badge> },
    { key: 'correlationId', label: t('compliance.correlation'), render: v => <span className="font-mono text-xs text-gray-500">{v ? String(v) : '-'}</span> },
    { key: 'ipAddress', label: t('compliance.ipAddress'), render: (v, row) => <span className="text-xs text-gray-500">{String(v ?? row.ip ?? '-')}</span> },
  ];

  if (error) return <ErrorState error={error} retry={refetch} />;

  return (
    <div>
      <PageHeader title={t('navigation.auditLogs')} subtitle={t('compliance.systemActivityAndSecurityTrail')} />
      <DataTable columns={columns} data={logs} loading={isLoading} searchable searchPlaceholder="Search logs..." />
    </div>
  );
}
