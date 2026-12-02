'use client';
import React from 'react';
import PageHeader from '@/components/ui/PageHeader';
import DataTable, { Column } from '@/components/ui/DataTable';
import Badge from '@/components/ui/Badge';
import ErrorState from '@/components/ui/ErrorState';
import { useAuditLogs } from '@/hooks/useUsers';
import { formatDate } from '@/lib/utils';

export default function AuditLogsPage() {
  const { data: logs = [], isLoading, error, refetch } = useAuditLogs();

  const actionColors: Record<string, 'success' | 'info' | 'warning' | 'danger' | 'default'> = {
    CREATE: 'success', UPDATE: 'info', DELETE: 'danger', LOGIN: 'default', APPROVE: 'warning',
  };

  const columns: Column<Record<string, unknown>>[] = [
    { key: 'timestamp', label: 'Timestamp', render: v => formatDate(String(v ?? '')) },
    { key: 'username', label: 'User', render: v => <span className="font-medium">{String(v ?? 'system')}</span> },
    { key: 'action', label: 'Action', render: v => <Badge variant={actionColors[String(v)] ?? 'default'}>{String(v)}</Badge> },
    {
      key: 'entityType',
      label: 'Entity',
      render: (v, row) => (
        <span className="font-mono text-xs">
          {String(v ?? row.resource ?? '-')} {row.entityId || row.resourceId ? `#${row.entityId ?? row.resourceId}` : ''}
        </span>
      ),
    },
    {
      key: 'newValue',
      label: 'Change / Details',
      render: (v, row) => {
        const prev = row.previousValue ? `From: ${String(row.previousValue)} -> ` : '';
        const next = String(v ?? row.details ?? '');
        return prev || next ? (
          <span className="text-xs text-gray-600 dark:text-gray-400">{prev}{next}</span>
        ) : '-';
      },
    },
    { key: 'branchId', label: 'Branch', render: v => <span className="text-xs text-gray-500">{v ? String(v) : 'Org-wide'}</span> },
    { key: 'outcome', label: 'Outcome', render: v => <Badge variant={String(v) === 'FAILURE' ? 'danger' : 'success'}>{String(v ?? 'SUCCESS')}</Badge> },
    { key: 'correlationId', label: 'Correlation', render: v => <span className="font-mono text-xs text-gray-500">{v ? String(v) : '-'}</span> },
    { key: 'ipAddress', label: 'IP Address', render: (v, row) => <span className="text-xs text-gray-500">{String(v ?? row.ip ?? '-')}</span> },
  ];

  if (error) return <ErrorState error={error} retry={refetch} />;

  return (
    <div>
      <PageHeader title="Audit Logs" subtitle="System activity and security trail" />
      <DataTable columns={columns} data={logs} loading={isLoading} searchable searchPlaceholder="Search logs..." />
    </div>
  );
}
