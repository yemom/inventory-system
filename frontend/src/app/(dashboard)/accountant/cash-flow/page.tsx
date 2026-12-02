'use client';
import React, { useCallback, useEffect, useState } from 'react';
import PageHeader from '@/components/ui/PageHeader';
import { Card, CardContent, CardHeader } from '@/components/ui/Card';
import StatCard from '@/components/ui/StatCard';
import Button from '@/components/ui/Button';
import Badge from '@/components/ui/Badge';
import ErrorState from '@/components/ui/ErrorState';
import { accountingApi, CashFlowStatementReport } from '@/lib/api/accountingApi';
import { formatCurrency } from '@/lib/utils';
import { ArrowDownLeft, ArrowUpRight, Landmark, Wallet } from 'lucide-react';

export default function CashFlowStatementPage() {
  const [from, setFrom] = useState(() => {
    const d = new Date();
    d.setDate(1);
    return d.toISOString().slice(0, 10);
  });
  const [to, setTo] = useState(() => new Date().toISOString().slice(0, 10));
  const [report, setReport] = useState<CashFlowStatementReport | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<unknown>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setReport(await accountingApi.cashFlow(from, to));
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, [from, to]);

  useEffect(() => {
    void load();
  }, [load]);

  if (error) return <ErrorState error={error} retry={() => void load()} />;

  return (
    <div className="space-y-6">
      <PageHeader
        title="Cash Flow Statement"
        subtitle="GL-backed Operating, Investing, and Financing cash movements"
        actions={
          <div className="flex items-center gap-2">
            <input type="date" value={from} onChange={(e) => setFrom(e.target.value)} className="rounded-lg border px-2.5 py-1.5 text-sm dark:bg-gray-900 dark:border-gray-700" />
            <input type="date" value={to} onChange={(e) => setTo(e.target.value)} className="rounded-lg border px-2.5 py-1.5 text-sm dark:bg-gray-900 dark:border-gray-700" />
            <Button variant="secondary" onClick={() => void load()}>Refresh</Button>
          </div>
        }
      />

      {report && (
        <>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            <StatCard title="Opening Cash & Bank" value={formatCurrency(report.openingCashBalance)} icon={<Wallet size={18} />} />
            <StatCard title="Operating Cash Flow" value={formatCurrency(report.operatingCashFlow)} icon={<ArrowDownLeft size={18} />} />
            <StatCard title="Investing & Financing" value={formatCurrency(report.investingCashFlow + report.financingCashFlow)} icon={<ArrowUpRight size={18} />} />
            <StatCard title="Closing Cash & Bank" value={formatCurrency(report.closingCashBalance)} icon={<Landmark size={18} />} />
          </div>

          <Card>
            <CardHeader>
              <h3 className="font-semibold text-gray-800 dark:text-gray-200">
                Cash Movements ({report.details.length})
              </h3>
              <p className="text-xs text-gray-500">{report.basis}</p>
            </CardHeader>
            <CardContent>
              {loading ? (
                <p className="text-sm text-gray-500">Loading cash flow lines...</p>
              ) : report.details.length === 0 ? (
                <p className="text-sm text-gray-500">No posted cash/bank movements in the selected range.</p>
              ) : (
                <div className="overflow-x-auto">
                  <table className="w-full text-sm text-left">
                    <thead>
                      <tr className="border-b border-gray-200 dark:border-gray-700 text-xs uppercase text-gray-500">
                        <th className="py-2 pr-4">Date</th>
                        <th className="py-2 pr-4">Section</th>
                        <th className="py-2 pr-4">Reference</th>
                        <th className="py-2 pr-4">Description</th>
                        <th className="py-2 text-right">Net Cash Impact</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-gray-100 dark:divide-gray-800">
                      {report.details.map((row, idx) => (
                        <tr key={`${row.reference}-${idx}`}>
                          <td className="py-2.5 pr-4 text-xs text-gray-500">{row.date}</td>
                          <td className="py-2.5 pr-4"><Badge variant="info">{row.section}</Badge></td>
                          <td className="py-2.5 pr-4 font-mono text-xs">{row.reference}</td>
                          <td className="py-2.5 pr-4">{row.description}</td>
                          <td className={`py-2.5 text-right font-semibold ${row.amount >= 0 ? 'text-green-600' : 'text-red-600'}`}>
                            {formatCurrency(row.amount)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </CardContent>
          </Card>
        </>
      )}
    </div>
  );
}
