'use client';
import React from 'react';
import Modal from './Modal';
import Button from './Button';
import { AlertTriangle } from 'lucide-react';
import { useLocale } from '@/i18n';

interface ConfirmDialogProps {
  open: boolean;
  onClose: () => void;
  onConfirm: () => void;
  title?: string;
  message?: string;
  confirmLabel?: string;
  loading?: boolean;
}

export default function ConfirmDialog({
  open, onClose, onConfirm,
  title,
  message,
  confirmLabel,
  loading,
}: ConfirmDialogProps) {
  const { t } = useLocale();
  const resolvedTitle = title ?? t('common.confirmAction');
  const resolvedMessage = message ?? t('common.confirmActionMessage');
  const resolvedConfirmLabel = confirmLabel ?? t('common.confirm');

  return (
    <Modal open={open} onClose={onClose} size="sm" ariaLabel={resolvedTitle}>
      <div className="flex flex-col items-center text-center gap-4">
        <AlertTriangle size={40} className="text-amber-500" />
        <h2 className="text-lg font-semibold text-gray-900 dark:text-gray-100">{resolvedTitle}</h2>
        <p className="text-sm text-gray-500 dark:text-gray-500">{resolvedMessage}</p>
        <div className="flex gap-3 w-full">
          <Button variant="outline" className="flex-1" onClick={onClose}>{t('common.cancel')}</Button>
          <Button variant="danger" className="flex-1" onClick={onConfirm} loading={loading}>{resolvedConfirmLabel}</Button>
        </div>
      </div>
    </Modal>
  );
}
