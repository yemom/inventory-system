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
import { accountingApi, AgingReport, CreditNoteRow } from '@/lib/api/accountingApi';
import { formatCurrency } from '@/lib/utils';

export default function AgingAndCreditNotesPage() {
  const { t } = useLocale();
  const { toast } = useToast();
  const [arAging, setArAging] = useState<AgingReport | null>(null);
  const [apAging, setApAging] = useState<AgingReport | null>(null);
  const [creditNotes, setCreditNotes] = useState<CreditNoteRow[]>([]);
  const [error, setError] = useState<unknown>(null);

  const [noteType, setNoteType] = useState<'CUSTOMER' | 'SUPPLIER'>('CUSTOMER');
  const [partnerId, setPartnerId] = useState('');
  const [amount, setAmount] = useState('');
  const [reason, setReason] = useState('');

  const load = useCallback(async () => {
    setError(null);
    try {
      const [ar, ap, cns] = await Promise.all([
        accountingApi.arAging(),
        accountingApi.apAging(),
        accountingApi.creditNotes(),
      ]);
      setArAging(ar);
      setApAging(ap);
      setCreditNotes(cns);
    } catch (err) {
      setError(err);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const handleIssue = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await accountingApi.issueCreditNote({
        noteType,
        ...(noteType === 'CUSTOMER' ? { customerId: Number(partnerId) } : { supplierId: Number(partnerId) }),
        amount: Number(amount),
        reason,
      });
      setPartnerId(''); setAmount(''); setReason('');
      toast('success', 'Credit note issued and posted to GL');
      await load();
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', msg || 'Failed to issue credit note');
    }
  };

  if (error) return <ErrorState error={error} retry={() => void load()} />;

  return (
    <div className="space-y-6">
      <PageHeader title={t('accounting.arApAgingCreditNotes')} subtitle={t('accounting.subledgerAgingBuckets030')} />

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <AgingCard title={t('accounting.accountsReceivableAging')} report={arAging} />
        <AgingCard title={t('accounting.accountsPayableAging')} report={apAging} />
      </div>

      <Card>
        <CardHeader><h3 className="font-semibold">{t('accounting.issueCustomerSupplierCreditNote')}</h3></CardHeader>
        <CardContent>
          <form onSubmit={(e) => void handleIssue(e)} className="grid grid-cols-1 md:grid-cols-5 gap-3 items-end">
            <Select
              label={t('accounting.noteType')}
              value={noteType}
              onChange={(e) => setNoteType(e.target.value as 'CUSTOMER' | 'SUPPLIER')}
              options={[
                { label: t('accounting.customerCreditNote'), value: 'CUSTOMER' },
                { label: t('accounting.supplierCreditNote'), value: 'SUPPLIER' },
              ]}
            />
            <Input label={noteType === 'CUSTOMER' ? 'Customer ID' : 'Supplier ID'} type="number" value={partnerId} onChange={(e) => setPartnerId(e.target.value)} required />
            <Input label={t('accounting.amountEtb')} type="number" step="0.01" min="0.01" value={amount} onChange={(e) => setAmount(e.target.value)} required />
            <Input label={t('accounting.reason')} value={reason} onChange={(e) => setReason(e.target.value)} required />
            <Button type="submit">{t('accounting.issueCreditNote')}</Button>
          </form>
        </CardContent>
      </Card>

      <Card>
        <CardHeader><h3 className="font-semibold">{t('accounting.creditNotes')}{creditNotes.length})</h3></CardHeader>
        <CardContent>
          {creditNotes.length === 0 ? (
            <p className="text-sm text-gray-500">{t('accounting.noCreditNotesIssuedYet')}</p>
          ) : (
            <table className="w-full text-sm text-left">
              <thead>
                <tr className="border-b text-xs uppercase text-gray-500">
                  <th className="py-2">{t('authentication.passwordNumber')}</th><th className="py-2">{t('accounting.type')}</th><th className="py-2">{t('accounting.partner')}</th><th className="py-2">{t('common.amount')}</th><th className="py-2">{t('accounting.applied')}</th><th className="py-2">{t('common.status')}</th>
                </tr>
              </thead>
              <tbody className="divide-y dark:divide-gray-800">
                {creditNotes.map((cn) => (
                  <tr key={cn.id}>
                    <td className="py-2.5 font-mono text-xs">{cn.creditNoteNumber}</td>
                    <td className="py-2.5"><Badge variant="info">{cn.noteType}</Badge></td>
                    <td className="py-2.5">{cn.customerName || cn.supplierName || '-'}</td>
                    <td className="py-2.5 font-medium">{formatCurrency(Number(cn.amount))}</td>
                    <td className="py-2.5">{formatCurrency(Number(cn.appliedAmount))}</td>
                    <td className="py-2.5"><Badge variant={cn.status === 'APPLIED' ? 'success' : 'warning'}>{cn.status}</Badge></td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </CardContent>
      </Card>
    </div>
  );
}

function AgingCard({ title, report }: { title: string; report: AgingReport | null }) {
  const { t } = useLocale();
  return (
    <Card>
      <CardHeader>
        <h3 className="font-semibold">{title}</h3>
        {report && <p className="text-xs text-gray-500">{t('accounting.totalOutstanding')} {formatCurrency(Number(report.grandTotalOutstanding))}</p>}
      </CardHeader>
      <CardContent>
        {!report || report.rows.length === 0 ? (
          <p className="text-sm text-gray-500">{t('accounting.noOpenBalances')}</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-xs text-left">
              <thead>
                <tr className="border-b uppercase text-gray-500">
                  <th className="py-2">{t('accounting.partner')}</th><th className="py-2 text-right">0-30d</th><th className="py-2 text-right">31-60d</th><th className="py-2 text-right">61-90d</th><th className="py-2 text-right">90+d</th><th className="py-2 text-right">{t('POS.total')}</th>
                </tr>
              </thead>
              <tbody className="divide-y dark:divide-gray-800">
                {report.rows.map((r, i) => (
                  <tr key={`${r.partnerName}-${i}`}>
                    <td className="py-2 font-medium">{r.partnerName}</td>
                    <td className="py-2 text-right">{formatCurrency(Number(r.current0To30))}</td>
                    <td className="py-2 text-right">{formatCurrency(Number(r.days31To60))}</td>
                    <td className="py-2 text-right">{formatCurrency(Number(r.days61To90))}</td>
                    <td className="py-2 text-right">{formatCurrency(Number(r.daysOver90))}</td>
                    <td className="py-2 text-right font-semibold">{formatCurrency(Number(r.totalOutstanding))}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </CardContent>
    </Card>
  );
}
