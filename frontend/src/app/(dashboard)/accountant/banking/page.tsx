'use client';
import { useLocale } from '@/i18n';
import React, { useCallback, useEffect, useState } from 'react';
import PageHeader from '@/components/ui/PageHeader';
import { Card, CardContent, CardHeader } from '@/components/ui/Card';
import Button from '@/components/ui/Button';
import Badge from '@/components/ui/Badge';
import Input from '@/components/ui/Input';
import Select from '@/components/ui/Select';
import ErrorState from '@/components/ui/ErrorState';
import { useToast } from '@/components/ui/ToastProvider';
import {
  bankingApi,
  BankAccountRow,
  BankReconciliationRow,
  BankTransactionRow,
} from '@/lib/api/bankingApi';
import { formatCurrency } from '@/lib/utils';

export default function BankingPage() {
  const { t } = useLocale();
  const { toast } = useToast();
  const [accounts, setAccounts] = useState<BankAccountRow[]>([]);
  const [selectedAccountId, setSelectedAccountId] = useState<number | null>(null);
  const [transactions, setTransactions] = useState<BankTransactionRow[]>([]);
  const [reconciliations, setReconciliations] = useState<BankReconciliationRow[]>([]);
  const [error, setError] = useState<unknown>(null);

  const [acctName, setAcctName] = useState('');
  const [acctNumber, setAcctNumber] = useState('');
  const [bankName, setBankName] = useState('');
  const [acctType, setAcctType] = useState('BANK');
  const [openingBal, setOpeningBal] = useState('0');

  const [txType, setTxType] = useState<'RECEIPT' | 'DISBURSEMENT' | 'TRANSFER'>('RECEIPT');
  const [txAmount, setTxAmount] = useState('');
  const [txRef, setTxRef] = useState('');
  const [txDesc, setTxDesc] = useState('');
  const [destId, setDestId] = useState('');

  const [stmtBalance, setStmtBalance] = useState('');
  const [stmtDate, setStmtDate] = useState(() => new Date().toISOString().slice(0, 10));

  const load = useCallback(async () => {
    setError(null);
    try {
      const rows = await bankingApi.listAccounts();
      setAccounts(rows);
      const targetId = selectedAccountId ?? rows[0]?.id ?? null;
      setSelectedAccountId(targetId);
      if (targetId) {
        const [txs, recons] = await Promise.all([
          bankingApi.listTransactions(targetId),
          bankingApi.listReconciliations(targetId),
        ]);
        setTransactions(txs);
        setReconciliations(recons);
      }
    } catch (err) {
      setError(err);
    }
  }, [selectedAccountId]);

  useEffect(() => {
    void load();
  }, [load]);

  const handleCreateAccount = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const created = await bankingApi.createAccount({
        accountName: acctName,
        accountNumber: acctNumber,
        bankName: bankName || 'CBE',
        accountType: acctType,
        openingBalance: Number(openingBal || 0),
      });
      setAcctName(''); setAcctNumber(''); setBankName(''); setOpeningBal('0');
      setSelectedAccountId(created.id);
      toast('success', 'Bank/cash account created');
      await load();
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', msg || 'Failed to create account');
    }
  };

  const handleRecordTx = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedAccountId) return;
    try {
      await bankingApi.recordTransaction(selectedAccountId, {
        transactionType: txType,
        amount: Number(txAmount),
        reference: txRef || undefined,
        description: txDesc || undefined,
        counterpartyAccountId: txType === 'TRANSFER' && destId ? Number(destId) : undefined,
      });
      setTxAmount(''); setTxRef(''); setTxDesc('');
      toast('success', 'Bank transaction posted to GL');
      await load();
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', msg || 'Transaction failed');
    }
  };

  const handleReconcile = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedAccountId) return;
    try {
      const unrecIds = transactions.filter((t) => !t.reconciled).map((t) => t.id);
      const res = await bankingApi.reconcile(selectedAccountId, {
        statementDate: stmtDate,
        statementEndingBalance: Number(stmtBalance),
        clearedTransactionIds: unrecIds,
        notes: 'Statement reconciliation',
      });
      toast('success', `Reconciliation recorded (${res.status})`);
      setStmtBalance('');
      await load();
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', msg || 'Reconciliation failed');
    }
  };

  if (error) return <ErrorState error={error} retry={() => void load()} />;

  return (
    <div className="space-y-6">
      <PageHeader title={t('accounting.cashBankManagement')} subtitle={t('accounting.manageCashBankAccountsTransfers')} />

      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        {accounts.map((acc) => (
          <Card key={acc.id} className={selectedAccountId === acc.id ? 'ring-2 ring-blue-500' : ''}>
            <CardContent className="pt-4">
              <div className="flex items-start justify-between">
                <div>
                  <p className="font-semibold text-gray-900 dark:text-gray-100">{acc.accountName}</p>
                  <p className="text-xs text-gray-500">{acc.bankName} · {acc.accountNumber}</p>
                </div>
                <Badge variant="info">{acc.accountType}</Badge>
              </div>
              <p className="mt-3 text-xl font-bold">{formatCurrency(Number(acc.currentBalance))}</p>
              <Button size="sm" variant="secondary" className="mt-3" onClick={() => setSelectedAccountId(acc.id)}>
                {t('accounting.selectAccount')} </Button>
            </CardContent>
          </Card>
        ))}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <Card>
          <CardHeader><h3 className="font-semibold">{t('accounting.newCashBankAccount')}</h3></CardHeader>
          <CardContent>
            <form onSubmit={(e) => void handleCreateAccount(e)} className="grid grid-cols-2 gap-3">
              <Input label={t('accounting.accountName')} value={acctName} onChange={(e) => setAcctName(e.target.value)} required />
              <Input label={t('accounting.accountNumber')} value={acctNumber} onChange={(e) => setAcctNumber(e.target.value)} required />
              <Input label={t('accounting.bankInstitution')} value={bankName} onChange={(e) => setBankName(e.target.value)} placeholder={t('accounting.cbeTelebirrSafe')} />
              <Select
                label={t('accounting.type')}
                value={acctType}
                onChange={(e) => setAcctType(e.target.value)}
                options={[
                  { label: t('accounting.bankAccount'), value: 'BANK' },
                  { label: t('accounting.cashRegister'), value: 'CASH' },
                  { label: t('accounting.mobileMoney'), value: 'MOBILE_MONEY' },
                ]}
              />
              <Input label={t('accounting.openingBalanceEtb')} type="number" step="0.01" value={openingBal} onChange={(e) => setOpeningBal(e.target.value)} />
              <div className="flex items-end"><Button type="submit" className="w-full">{t('authentication.create')}</Button></div>
            </form>
          </CardContent>
        </Card>

        {selectedAccountId && (
          <Card>
            <CardHeader><h3 className="font-semibold">{t('accounting.recordReceiptDisbursementTransfer')}</h3></CardHeader>
            <CardContent>
              <form onSubmit={(e) => void handleRecordTx(e)} className="grid grid-cols-2 gap-3">
                <Select
                  label={t('accounting.transactionType')}
                  value={txType}
                  onChange={(e) => setTxType(e.target.value as 'RECEIPT' | 'DISBURSEMENT' | 'TRANSFER')}
                  options={[
                    { label: t('accounting.receiptDeposit'), value: 'RECEIPT' },
                    { label: t('accounting.disbursementFee'), value: 'DISBURSEMENT' },
                    { label: t('accounting.interAccountTransfer'), value: 'TRANSFER' },
                  ]}
                />
                <Input label={t('accounting.amountEtb')} type="number" step="0.01" min="0.01" value={txAmount} onChange={(e) => setTxAmount(e.target.value)} required />
                {txType === 'TRANSFER' && (
                  <Select
                    label={t('accounting.destinationAccount')}
                    value={destId}
                    onChange={(e) => setDestId(e.target.value)}
                    placeholder={t('accounting.selectTargetAccount')}
                    options={accounts.filter((a) => a.id !== selectedAccountId).map((a) => ({ label: a.accountName, value: String(a.id) }))}
                  />
                )}
                <Input label={t('common.reference')} value={txRef} onChange={(e) => setTxRef(e.target.value)} placeholder={t('accounting.optional')} />
                <Input label={t('accounting.description')} value={txDesc} onChange={(e) => setTxDesc(e.target.value)} />
                <div className="flex items-end"><Button type="submit" className="w-full">{t('accounting.postToBankAmpGl')}</Button></div>
              </form>
            </CardContent>
          </Card>
        )}
      </div>

      {selectedAccountId && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          <Card>
            <CardHeader><h3 className="font-semibold">{t('accounting.transactions')}</h3></CardHeader>
            <CardContent>
              {transactions.length === 0 ? (
                <p className="text-sm text-gray-500">{t('accounting.noBankTransactionsYet')}</p>
              ) : (
                <table className="w-full text-sm text-left">
                  <thead>
                    <tr className="border-b text-xs uppercase text-gray-500">
                      <th className="py-2">{t('accounting.date')}</th><th className="py-2">{t('accounting.type')}</th><th className="py-2">{t('accounting.ref')}</th><th className="py-2 text-right">{t('common.amount')}</th><th className="py-2 text-right">{t('accounting.cleared')}</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y dark:divide-gray-800">
                    {transactions.map((t) => (
                      <tr key={t.id}>
                        <td className="py-2 text-xs">{t.transactionDate}</td>
                        <td className="py-2"><Badge variant="default">{t.transactionType}</Badge></td>
                        <td className="py-2 font-mono text-xs">{t.reference}</td>
                        <td className="py-2 text-right font-medium">{formatCurrency(Number(t.amount))}</td>
                        <td className="py-2 text-right"><Badge variant={t.reconciled ? 'success' : 'warning'}>{t.reconciled ? 'Yes' : 'No'}</Badge></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader><h3 className="font-semibold">{t('accounting.bankStatementReconciliation')}</h3></CardHeader>
            <CardContent className="space-y-4">
              <form onSubmit={(e) => void handleReconcile(e)} className="grid grid-cols-3 gap-3 items-end">
                <Input label={t('accounting.statementDate')} type="date" value={stmtDate} onChange={(e) => setStmtDate(e.target.value)} required />
                <Input label={t('accounting.statementEndingBalance')} type="number" step="0.01" value={stmtBalance} onChange={(e) => setStmtBalance(e.target.value)} required />
                <Button type="submit">{t('accounting.reconcile')}</Button>
              </form>
              {reconciliations.length > 0 && (
                <div className="space-y-2 text-xs">
                  {reconciliations.map((r) => (
                    <div key={r.id} className="flex items-center justify-between border-b pb-1.5 dark:border-gray-800">
                      <span>{r.statementDate} {t('accounting.stmt')} {formatCurrency(Number(r.statementEndingBalance))} {t('accounting.book')} {formatCurrency(Number(r.bookBalance))}</span>
                      <Badge variant={r.status === 'RECONCILED' ? 'success' : 'warning'}>{r.status}</Badge>
                    </div>
                  ))}
                </div>
              )}
            </CardContent>
          </Card>
        </div>
      )}
    </div>
  );
}
