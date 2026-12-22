'use client';
import { useLocale } from '@/i18n';
import React, { useCallback, useEffect, useState } from 'react';
import PageHeader from '@/components/ui/PageHeader';
import { Card, CardContent, CardHeader } from '@/components/ui/Card';
import Button from '@/components/ui/Button';
import Badge from '@/components/ui/Badge';
import Input from '@/components/ui/Input';
import ErrorState from '@/components/ui/ErrorState';
import { useToast } from '@/components/ui/ToastProvider';
import { useAuth } from '@/lib/auth/AuthProvider';
import { accountingApi, AccountingPeriodRow } from '@/lib/api/accountingApi';
import { formatDate } from '@/lib/utils';

export default function AccountingPeriodsPage() {
  const { t } = useLocale();
  const { toast } = useToast();
  const { hasPermission } = useAuth();
  const canClose = hasPermission('ACCOUNTING_PERIOD_CLOSE');
  const canPost = hasPermission('ACCOUNTING_JOURNAL_POST');

  const [periods, setPeriods] = useState<AccountingPeriodRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<unknown>(null);
  const [newPeriodCode, setNewPeriodCode] = useState(() => new Date().toISOString().slice(0, 7));

  const [obDate, setObDate] = useState(() => new Date().toISOString().slice(0, 10));
  const [debitCode, setDebitCode] = useState('1020');
  const [creditCode, setCreditCode] = useState('3010');
  const [obAmount, setObAmount] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setPeriods(await accountingApi.periods());
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const handleClose = async (code: string) => {
    try {
      await accountingApi.closePeriod(code, 'Period closed via Accounting Periods Console');
      toast('success', `Closed fiscal period ${code}`);
      await load();
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', msg || `Failed to close ${code}`);
    }
  };

  const handleReopen = async (code: string) => {
    try {
      await accountingApi.reopenPeriod(code, 'Reopened for post-close adjustment');
      toast('success', `Reopened fiscal period ${code}`);
      await load();
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', msg || `Failed to reopen ${code}`);
    }
  };

  const handleOpeningBalance = async (e: React.FormEvent) => {
    e.preventDefault();
    const amount = Number(obAmount);
    if (!Number.isFinite(amount) || amount <= 0) {
      toast('error', 'Enter a positive opening balance amount');
      return;
    }
    try {
      await accountingApi.postOpeningBalances({
        entryDate: obDate,
        description: `Opening balance ${debitCode} / ${creditCode}`,
        lines: [
          { accountCode: debitCode, debit: amount, credit: 0, description: t('accounting.openingDebit') },
          { accountCode: creditCode, debit: 0, credit: amount, description: t('accounting.openingCredit') },
        ],
      });
      setObAmount('');
      toast('success', 'Balanced opening entry posted to General Ledger');
      await load();
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', msg || 'Failed to post opening balances');
    }
  };

  if (error) return <ErrorState error={error} retry={() => void load()} />;

  return (
    <div className="space-y-6">
      <PageHeader
        title={t('accounting.fiscalPeriodsOpeningBalances')}
        subtitle={t('accounting.manageOpenClosedMonthlyPeriods')}
        actions={
          canClose ? (
            <div className="flex items-center gap-2">
              <input
                type="month"
                value={newPeriodCode}
                onChange={(e) => setNewPeriodCode(e.target.value)}
                className="rounded-lg border border-gray-300 dark:border-gray-700 bg-white dark:bg-gray-900 px-3 py-1.5 text-sm"
              />
              <Button onClick={() => void handleClose(newPeriodCode)}>
                {t('common.close')} {newPeriodCode}
              </Button>
            </div>
          ) : null
        }
      />

      <Card>
        <CardHeader>
          <h3 className="font-semibold text-gray-800 dark:text-gray-200">{t('navigation.fiscalPeriods')}</h3>
        </CardHeader>
        <CardContent>
          {loading ? (
            <p className="text-sm text-gray-500">{t('accounting.loadingFiscalPeriods')}</p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm text-left">
                <thead>
                  <tr className="border-b border-gray-200 dark:border-gray-700 text-xs uppercase text-gray-500">
                    <th className="py-2 pr-4">{t('accounting.period')}</th>
                    <th className="py-2 pr-4">{t('accounting.window')}</th>
                    <th className="py-2 pr-4">{t('common.status')}</th>
                    <th className="py-2 pr-4">{t('accounting.closedReopened')}</th>
                    <th className="py-2 pr-4">{t('accounting.notes')}</th>
                    <th className="py-2 text-right">{t('common.actions')}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-gray-100 dark:divide-gray-800">
                  {periods.map((p) => (
                    <tr key={p.id}>
                      <td className="py-3 pr-4 font-mono font-semibold">{p.periodCode}</td>
                      <td className="py-3 pr-4 text-xs text-gray-500">{p.startDate} {t('common.to')} {p.endDate}</td>
                      <td className="py-3 pr-4">
                        <Badge variant={p.status === 'CLOSED' ? 'danger' : 'success'}>{p.status}</Badge>
                      </td>
                      <td className="py-3 pr-4 text-xs text-gray-500">
                        {p.closedAt ? `Closed ${formatDate(p.closedAt)}` : 'Open'}
                      </td>
                      <td className="py-3 pr-4 text-xs text-gray-600 dark:text-gray-500">{p.notes || '-'}</td>
                      <td className="py-3 text-right">
                        {canClose && (
                          p.status === 'CLOSED' ? (
                            <Button size="sm" variant="secondary" onClick={() => void handleReopen(p.periodCode)}>
                              {t('accounting.reopen')} </Button>
                          ) : (
                            <Button size="sm" variant="danger" onClick={() => void handleClose(p.periodCode)}>
                              {t('accounting.closePeriod')} </Button>
                          )
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </CardContent>
      </Card>

      {canPost && (
        <Card>
          <CardHeader>
            <h3 className="font-semibold text-gray-800 dark:text-gray-200">{t('accounting.postBalancedOpeningBalances')}</h3>
          </CardHeader>
          <CardContent>
            <form onSubmit={(e) => void handleOpeningBalance(e)} className="grid grid-cols-1 md:grid-cols-5 gap-4 items-end">
              <Input label={t('accounting.effectiveDate')} type="date" value={obDate} onChange={(e) => setObDate(e.target.value)} required />
              <Input label={t('accounting.debitAccountCode')} value={debitCode} onChange={(e) => setDebitCode(e.target.value)} required />
              <Input label={t('accounting.creditAccountCode')} value={creditCode} onChange={(e) => setCreditCode(e.target.value)} required />
              <Input label={t('accounting.amountEtb')} type="number" step="0.01" min="0.01" value={obAmount} onChange={(e) => setObAmount(e.target.value)} required />
              <Button type="submit">{t('accounting.postOpeningEntry')}</Button>
            </form>
          </CardContent>
        </Card>
      )}
    </div>
  );
}
