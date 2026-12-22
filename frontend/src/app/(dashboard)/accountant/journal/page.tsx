'use client';

import React, { useState, useEffect, useCallback } from 'react';
import {
  FileSpreadsheet, Plus, RefreshCw, CheckCircle, AlertCircle, Shield,
  ChevronDown, ChevronRight, RotateCcw, Send, Check, Filter, Search,
} from 'lucide-react';
import PageHeader from '@/components/ui/PageHeader';
import Button from '@/components/ui/Button';
import Input from '@/components/ui/Input';
import Modal from '@/components/ui/Modal';
import { accountingApi, type JournalEntry, type Account, type CreateJournalLineRequest } from '@/lib/api/accountingApi';
import { useAuth } from '@/lib/auth/AuthProvider';
import { useLocale } from '@/i18n';

const STATUS_BADGES: Record<string, string> = {
  DRAFT: 'bg-amber-100 text-amber-800 dark:bg-amber-950/40 dark:text-amber-300',
  POSTED: 'bg-green-100 text-green-800 dark:bg-green-950/40 dark:text-green-300',
  REVERSED: 'bg-rose-100 text-rose-800 dark:bg-rose-950/40 dark:text-rose-300',
};

export default function JournalEntriesPage() {
  const { hasPermission } = useAuth();
  const { t, formatCurrency, formatDate } = useLocale();
  const [entries, setEntries] = useState<JournalEntry[]>([]);
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [expandedId, setExpandedId] = useState<number | null>(null);

  // Manual entry modal
  const [createOpen, setCreateOpen] = useState(false);
  const [entryDate, setEntryDate] = useState(new Date().toISOString().slice(0, 10));
  const [description, setDescription] = useState('');
  const [reference, setReference] = useState('');
  const [lines, setLines] = useState<CreateJournalLineRequest[]>([
    { accountId: undefined, debit: 0, credit: 0, description: '' },
    { accountId: undefined, debit: 0, credit: 0, description: '' },
  ]);
  const [submitting, setSubmitting] = useState(false);

  // Reversal modal
  const [reverseModalId, setReverseModalId] = useState<number | null>(null);
  const [reversalReason, setReversalReason] = useState('');
  const [reversing, setReversing] = useState(false);

  const canView = hasPermission('ACCOUNTING_VIEW') || hasPermission('FINANCIAL_REPORT_VIEW');
  const canCreate = hasPermission('ACCOUNTING_JOURNAL_CREATE');
  const canPost = hasPermission('ACCOUNTING_JOURNAL_POST');
  const canReverse = hasPermission('ACCOUNTING_JOURNAL_REVERSE');

  const fetchEntries = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [entriesData, accountsData] = await Promise.all([
        accountingApi.journalEntries(statusFilter !== 'ALL' ? { status: statusFilter } : undefined),
        accountingApi.accounts(),
      ]);
      setEntries(Array.isArray(entriesData) ? entriesData : []);
      setAccounts(Array.isArray(accountsData) ? accountsData : []);
    } catch (e: unknown) {
      setError((e as { message?: string })?.message ?? t('errors.loadJournalEntries'));
    } finally {
      setLoading(false);
    }
  }, [statusFilter, t]);

  useEffect(() => {
    if (canView) fetchEntries();
  }, [canView, fetchEntries]);

  const handleSyncOperations = async () => {
    setLoading(true);
    try {
      const count = await accountingApi.sync();
      alert(t('accounting.syncOperationsSuccess', { count }));
      fetchEntries();
    } catch (e: unknown) {
      alert((e as { message?: string })?.message ?? t('errors.syncOperationalEvents'));
      setLoading(false);
    }
  };

  const handlePost = async (id: number) => {
    if (!confirm(t('accounting.confirmPostJournalEntry'))) return;
    try {
      await accountingApi.postJournalEntry(id);
      fetchEntries();
    } catch (err: unknown) {
      alert((err as { response?: { data?: { message?: string } } })?.response?.data?.message ?? t('errors.postJournalEntry'));
    }
  };

  const handleReverse = async () => {
    if (!reverseModalId || !reversalReason.trim()) return;
    setReversing(true);
    try {
      await accountingApi.reverseJournalEntry(reverseModalId, reversalReason.trim());
      setReverseModalId(null);
      setReversalReason('');
      fetchEntries();
    } catch (err: unknown) {
      alert((err as { response?: { data?: { message?: string } } })?.response?.data?.message ?? t('errors.reverseJournalEntry'));
    } finally {
      setReversing(false);
    }
  };

  const addLine = () => {
    setLines(prev => [...prev, { accountId: undefined, debit: 0, credit: 0, description: '' }]);
  };

  const removeLine = (index: number) => {
    if (lines.length <= 2) return;
    setLines(prev => prev.filter((_, i) => i !== index));
  };

  const updateLine = (index: number, patch: Partial<CreateJournalLineRequest>) => {
    setLines(prev => prev.map((l, i) => (i === index ? { ...l, ...patch } : l)));
  };

  const totalDebit = lines.reduce((acc, l) => acc + (Number(l.debit) || 0), 0);
  const totalCredit = lines.reduce((acc, l) => acc + (Number(l.credit) || 0), 0);
  const isBalanced = Math.abs(totalDebit - totalCredit) < 0.001 && totalDebit > 0;

  const handleCreateEntry = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!isBalanced) {
      alert(t('validation.debitsMustEqualCredits'));
      return;
    }
    setSubmitting(true);
    try {
      await accountingApi.createJournalEntry({
        entryDate,
        description: description.trim(),
        reference: reference.trim() || undefined,
        sourceType: 'MANUAL',
        lines: lines.map(l => ({
          accountId: l.accountId,
          debit: Number(l.debit) || 0,
          credit: Number(l.credit) || 0,
          description: l.description?.trim() || undefined,
        })),
      });
      setCreateOpen(false);
      setDescription('');
      setReference('');
      setLines([
        { accountId: undefined, debit: 0, credit: 0, description: '' },
        { accountId: undefined, debit: 0, credit: 0, description: '' },
      ]);
      fetchEntries();
    } catch (err: unknown) {
      alert((err as { response?: { data?: { message?: string } } })?.response?.data?.message ?? t('errors.createJournalEntry'));
    } finally {
      setSubmitting(false);
    }
  };

  const statusLabel = (status: string) => {
    if (status === 'DRAFT') return t('common.draft');
    if (status === 'POSTED') return t('accounting.statusPosted');
    if (status === 'REVERSED') return t('accounting.statusReversed');
    return status;
  };

  if (!canView) {
    return (
      <div className="p-8 text-center text-gray-500">
        <Shield className="mx-auto mb-2 text-amber-500" size={32} />
        <p>{t('accounting.noPermissionJournalEntries')}</p>
      </div>
    );
  }

  return (
    <div className="space-y-6 p-6">
      <PageHeader
        title={t('accounting.journalEntries')}
        subtitle={t('accounting.journalEntriesSubtitle')}
        actions={
          <div className="flex items-center gap-3">
            {canPost && (
              <Button variant="outline" onClick={handleSyncOperations} className="flex items-center gap-1.5">
                <RotateCcw size={15} /> {t('accounting.syncOperations')}
              </Button>
            )}
            {canCreate && (
              <Button onClick={() => setCreateOpen(true)} className="flex items-center gap-1.5">
                <Plus size={16} /> {t('accounting.newEntry')}
              </Button>
            )}
            <button
              onClick={fetchEntries}
              disabled={loading}
              className="flex items-center gap-1.5 rounded-lg border border-gray-300 bg-white px-3 py-1.5 text-sm hover:bg-gray-50 disabled:opacity-50 dark:border-gray-600 dark:bg-gray-700"
            >
              <RefreshCw size={14} className={loading ? 'animate-spin' : ''} />
              {t('common.refresh')}
            </button>
          </div>
        }
      />

      {error && (
        <div className="rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-700">
          <AlertCircle className="mr-2 inline" size={16} />{error}
        </div>
      )}

      {/* Filter toolbar */}
      <div className="flex items-center justify-between rounded-xl border border-gray-200 bg-white p-4 dark:border-gray-700 dark:bg-gray-800">
        <span className="text-sm font-medium text-gray-700 dark:text-gray-300">
          {t('accounting.showingEntriesCount', { count: entries.length })}
        </span>
        <div className="flex items-center gap-2">
          <Filter size={14} className="text-gray-500" />
          <select
            value={statusFilter}
            onChange={e => setStatusFilter(e.target.value)}
            className="rounded-lg border border-gray-300 bg-white px-3 py-1.5 text-xs font-medium dark:border-gray-600 dark:bg-gray-700 dark:text-gray-200"
          >
            <option value="ALL">{t('accounting.allStatuses')}</option>
            <option value="POSTED">{t('accounting.postedOnly')}</option>
            <option value="DRAFT">{t('accounting.draftsOnly')}</option>
            <option value="REVERSED">{t('accounting.statusReversed')}</option>
          </select>
        </div>
      </div>

      {/* Entries List */}
      <div className="space-y-3">
        {loading ? (
          [...Array(4)].map((_, i) => (
            <div key={i} className="h-28 animate-pulse rounded-xl bg-gray-100 dark:bg-gray-800" />
          ))
        ) : entries.length === 0 ? (
          <div className="rounded-xl border border-gray-200 bg-white p-12 text-center text-gray-500 dark:border-gray-700 dark:bg-gray-800">
            <FileSpreadsheet size={36} className="mx-auto mb-2 opacity-40" />
            <p className="font-medium">{t('accounting.noJournalEntriesFound')}</p>
            <p className="mt-1 text-sm text-gray-500">
              {t('accounting.noJournalEntriesHint')}
            </p>
          </div>
        ) : (
          entries.map(e => {
            const isExpanded = expandedId === e.id;
            return (
              <div
                key={e.id}
                className="overflow-hidden rounded-xl border border-gray-200 bg-white shadow-sm transition-all dark:border-gray-700 dark:bg-gray-800"
              >
                {/* Header row */}
                <div
                  className="flex flex-wrap items-center justify-between gap-3 p-4 cursor-pointer hover:bg-gray-50/60 dark:hover:bg-gray-800/80"
                  onClick={() => setExpandedId(isExpanded ? null : e.id)}
                >
                  <div className="flex items-center gap-3">
                    <button className="text-gray-500">
                      {isExpanded ? <ChevronDown size={18} /> : <ChevronRight size={18} />}
                    </button>
                    <div>
                      <div className="flex items-center gap-2">
                        <span className="font-mono text-sm font-bold text-gray-900 dark:text-gray-100">{e.entryNumber}</span>
                        <span className={`rounded-full px-2 py-0.5 text-xs font-semibold ${STATUS_BADGES[e.status] || 'bg-gray-100'}`}>
                          {statusLabel(e.status)}
                        </span>
                        <span className="rounded bg-gray-100 px-2 py-0.5 text-[11px] text-gray-600 dark:bg-gray-700 dark:text-gray-300">
                          {e.sourceType}
                        </span>
                      </div>
                      <p className="mt-0.5 text-xs text-gray-500">
                        {t('accounting.dateLabel', { date: formatDate(e.entryDate) })} {e.reference ? `· ${t('accounting.refLabel', { reference: e.reference })}` : ''}
                      </p>
                    </div>
                  </div>

                  <div className="flex items-center gap-6">
                    <div className="text-right">
                      <p className="text-xs text-gray-500 uppercase tracking-wide">{t('common.amount')}</p>
                      <p className="font-mono text-sm font-bold text-gray-900 dark:text-gray-100">{formatCurrency(e.totalDebit)}</p>
                    </div>

                    <div className="flex items-center gap-2" onClick={ev => ev.stopPropagation()}>
                      {e.status === 'DRAFT' && canPost && (
                        <Button size="sm" onClick={() => handlePost(e.id)} className="flex items-center gap-1 text-xs">
                          <Check size={14} /> {t('accounting.post')}
                        </Button>
                      )}
                      {e.status === 'POSTED' && canReverse && (
                        <Button
                          size="sm"
                          variant="outline"
                          onClick={() => {
                            setReverseModalId(e.id);
                            setReversalReason('');
                          }}
                          className="flex items-center gap-1 text-xs text-rose-600 hover:text-rose-700"
                        >
                          <RotateCcw size={14} /> {t('accounting.reverse')}
                        </Button>
                      )}
                    </div>
                  </div>
                </div>

                {/* Description */}
                <div className="px-4 pb-2 text-xs text-gray-600 dark:text-gray-300">
                  {e.description}
                  {e.postedByName && (
                    <span className="ml-3 text-gray-500">
                      {t('accounting.postedByOn', { name: e.postedByName, date: formatDate(e.postedAt!) })}
                    </span>
                  )}
                  {e.reversalReason && (
                    <span className="ml-3 text-rose-500">{t('accounting.reversalReasonLabel', { reason: e.reversalReason })}</span>
                  )}
                </div>

                {/* Expanded Lines */}
                {isExpanded && (
                  <div className="border-t border-gray-100 bg-gray-50/50 p-4 dark:border-gray-700/60 dark:bg-gray-900/40">
                    <table className="min-w-full text-xs">
                      <thead>
                        <tr className="text-gray-500 uppercase tracking-wide text-[11px] border-b border-gray-200 dark:border-gray-700">
                          <th className="py-2 text-left">#</th>
                          <th className="py-2 text-left">{t('accounting.account')}</th>
                          <th className="py-2 text-left">{t('common.description')}</th>
                          <th className="py-2 text-right">{t('accounting.debitEtb')}</th>
                          <th className="py-2 text-right">{t('accounting.creditEtb')}</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-gray-100 dark:divide-gray-800">
                        {e.lines.map(l => (
                          <tr key={l.id}>
                            <td className="py-2 text-gray-500">{l.lineNumber}</td>
                            <td className="py-2 font-medium">
                              <span className="font-mono text-gray-600 dark:text-gray-500 mr-1.5">[{l.accountCode}]</span>
                              {l.accountName}
                            </td>
                            <td className="py-2 text-gray-500">{l.description || '—'}</td>
                            <td className="py-2 text-right font-mono font-medium text-gray-800 dark:text-gray-200">
                              {l.debit > 0 ? formatCurrency(l.debit) : '—'}
                            </td>
                            <td className="py-2 text-right font-mono font-medium text-gray-800 dark:text-gray-200">
                              {l.credit > 0 ? formatCurrency(l.credit) : '—'}
                            </td>
                          </tr>
                        ))}
                        <tr className="font-bold border-t border-gray-300 dark:border-gray-600">
                          <td colSpan={3} className="py-2 text-right">{t('accounting.totals')}:</td>
                          <td className="py-2 text-right font-mono text-gray-900 dark:text-gray-100">{formatCurrency(e.totalDebit)}</td>
                          <td className="py-2 text-right font-mono text-gray-900 dark:text-gray-100">{formatCurrency(e.totalCredit)}</td>
                        </tr>
                      </tbody>
                    </table>
                  </div>
                )}
              </div>
            );
          })
        )}
      </div>

      {/* New Journal Entry Modal */}
      <Modal open={createOpen} onClose={() => setCreateOpen(false)} title={t('accounting.newDoubleEntryJournal')}>
        <form onSubmit={handleCreateEntry} className="space-y-4 max-w-2xl">
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-medium text-gray-700 dark:text-gray-300">{t('accounting.transactionDateRequired')}</label>
              <Input type="date" value={entryDate} onChange={e => setEntryDate(e.target.value)} required />
            </div>
            <div>
              <label className="block text-xs font-medium text-gray-700 dark:text-gray-300">{t('accounting.referenceVoucher')}</label>
              <Input value={reference} onChange={e => setReference(e.target.value)} placeholder={t('accounting.referenceVoucherPlaceholder')} />
            </div>
          </div>
          <div>
            <label className="block text-xs font-medium text-gray-700 dark:text-gray-300">{t('accounting.descriptionRequired')}</label>
            <Input value={description} onChange={e => setDescription(e.target.value)} placeholder={t('accounting.descriptionPlaceholder')} required />
          </div>

          <div>
            <div className="flex items-center justify-between mb-2">
              <label className="text-xs font-semibold uppercase tracking-wide text-gray-600 dark:text-gray-500">{t('accounting.debitAndCreditLines')}</label>
              <Button type="button" size="sm" variant="outline" onClick={addLine}>{t('accounting.addLine')}</Button>
            </div>

            <div className="space-y-2 max-h-60 overflow-y-auto pr-1">
              {lines.map((l, idx) => (
                <div key={idx} className="flex items-center gap-2 rounded-lg border border-gray-200 bg-gray-50/50 p-2 text-xs dark:border-gray-700 dark:bg-gray-800/50">
                  <select
                    value={l.accountId ?? ''}
                    onChange={e => updateLine(idx, { accountId: Number(e.target.value) || undefined })}
                    className="flex-1 rounded border border-gray-300 bg-white p-1.5 text-xs dark:border-gray-600 dark:bg-gray-700"
                    required
                  >
                    <option value="">{t('accounting.selectAccountRequired')}</option>
                    {accounts.map(a => (
                      <option key={a.id} value={a.id}>
                        {a.code} — {a.name} ({a.category})
                      </option>
                    ))}
                  </select>
                  <input
                    type="number"
                    step="0.01"
                    min="0"
                    placeholder={t('accounting.debit')}
                    value={l.debit || ''}
                    onChange={e => updateLine(idx, { debit: parseFloat(e.target.value) || 0, credit: 0 })}
                    className="w-24 rounded border border-gray-300 bg-white p-1.5 text-right font-mono text-xs dark:border-gray-600 dark:bg-gray-700"
                  />
                  <input
                    type="number"
                    step="0.01"
                    min="0"
                    placeholder={t('accounting.credit')}
                    value={l.credit || ''}
                    onChange={e => updateLine(idx, { credit: parseFloat(e.target.value) || 0, debit: 0 })}
                    className="w-24 rounded border border-gray-300 bg-white p-1.5 text-right font-mono text-xs dark:border-gray-600 dark:bg-gray-700"
                  />
                  {lines.length > 2 && (
                    <button type="button" onClick={() => removeLine(idx)} className="text-red-500 hover:text-red-700 p-1">×</button>
                  )}
                </div>
              ))}
            </div>

            <div className="mt-3 flex items-center justify-between rounded-lg bg-gray-100 p-3 text-xs dark:bg-gray-800">
              <div>
                <span>{t('accounting.totalDebits')}: <strong className="font-mono">{formatCurrency(totalDebit)}</strong></span>
                <span className="ml-4">{t('accounting.totalCredits')}: <strong className="font-mono">{formatCurrency(totalCredit)}</strong></span>
              </div>
              <div>
                {isBalanced ? (
                  <span className="text-green-600 font-semibold flex items-center gap-1">
                    <CheckCircle size={14} /> {t('accounting.invariantBalanced')}
                  </span>
                ) : (
                  <span className="text-red-600 font-medium">
                    {t('accounting.outOfBalanceBy', { amount: formatCurrency(Math.abs(totalDebit - totalCredit)) })}
                  </span>
                )}
              </div>
            </div>
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <Button variant="outline" type="button" onClick={() => setCreateOpen(false)}>{t('common.cancel')}</Button>
            <Button type="submit" disabled={!isBalanced || submitting}>
              {submitting ? t('common.creating') : t('accounting.saveDraftEntry')}
            </Button>
          </div>
        </form>
      </Modal>

      {/* Reverse Modal */}
      <Modal open={reverseModalId !== null} onClose={() => setReverseModalId(null)} title={t('accounting.reversePostedEntry')}>
        <div className="space-y-4">
          <p className="text-sm text-gray-600 dark:text-gray-300">
            {t('accounting.reversePostedEntryDescription')}
          </p>
          <div>
            <label className="block text-xs font-medium text-gray-700 dark:text-gray-300">{t('accounting.reasonForReversalRequired')}</label>
            <Input
              value={reversalReason}
              onChange={e => setReversalReason(e.target.value)}
              placeholder={t('accounting.reversalReasonPlaceholder')}
              required
            />
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="outline" onClick={() => setReverseModalId(null)}>{t('common.cancel')}</Button>
            <Button onClick={handleReverse} disabled={reversing || !reversalReason.trim()} className="bg-rose-600 hover:bg-rose-700">
              {reversing ? t('accounting.reversing') : t('accounting.confirmReversal')}
            </Button>
          </div>
        </div>
      </Modal>
    </div>
  );
}
