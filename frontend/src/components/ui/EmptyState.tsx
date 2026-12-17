import React from 'react';
import { Package } from 'lucide-react';
import { useLocale } from '@/i18n';

interface EmptyStateProps {
  title?: string;
  message?: string;
  icon?: React.ReactNode;
  action?: React.ReactNode;
}

export default function EmptyState({
  title,
  message,
  icon,
  action,
}: EmptyStateProps) {
  const { t } = useLocale();
  return (
    <div className="flex flex-col items-center justify-center py-16 text-center">
      <div className="text-gray-300 dark:text-gray-600 mb-4">
        {icon ?? <Package size={48} />}
      </div>
      <h3 className="text-base font-semibold text-gray-700 dark:text-gray-300 mb-1">{title ?? t('common.noRecords')}</h3>
      <p className="text-sm text-gray-500 dark:text-gray-500 mb-6 max-w-xs">{message ?? t('common.noItemsYet')}</p>
      {action}
    </div>
  );
}
