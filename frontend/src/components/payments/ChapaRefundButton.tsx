"use client";
import { useLocale } from '@/i18n';

import React, { useEffect, useState } from "react";
import { RotateCcw } from "lucide-react";

import Button from "@/components/ui/Button";
import Input from "@/components/ui/Input";
import { useAuth } from "@/lib/auth/AuthProvider";
import {
  paymentsApi,
  type ChapaTransactionStatusView,
  type ChapaRefundResult,
} from "@/lib/api/paymentsApi";

/**
 * Executes a Chapa gateway refund for an already-APPROVED sale refund.
 * The manual refund approval workflow remains authoritative; this only
 * performs the gateway money movement and reconciliation.
 */
export default function ChapaRefundButton({ saleOrderId }: { saleOrderId: string | number }) {
  const { t } = useLocale();
  const { hasPermission } = useAuth();
  const [transactions, setTransactions] = useState<ChapaTransactionStatusView[]>([]);
  const [txRef, setTxRef] = useState("");
  const [amount, setAmount] = useState("");
  const [reason, setReason] = useState("");
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [refund, setRefund] = useState<ChapaRefundResult | null>(null);

  useEffect(() => {
    if (!hasPermission("PAYMENT_READ")) return;
    paymentsApi
      .chapaTransactionsForSale(saleOrderId)
      .then((rows) => {
        setTransactions(rows ?? []);
        if (rows?.length) {
          setTxRef(rows[0].txRef);
          setAmount(String(rows[0].amount ?? 0));
        }
      })
      .catch(() => setTransactions([]));
  }, [saleOrderId, hasPermission]);

  const canRefund = hasPermission("PAYMENT_CREATE");

  async function initiate() {
    if (!canRefund || !txRef || !amount) return;
    setBusy(true);
    setMessage(null);
    try {
      const key = `chapa-refund-${saleOrderId}-${txRef}-${Date.now()}-${Math.random().toString(36).slice(2)}`;
      const result = await paymentsApi.chapaRefund({
        txRef,
        amount: Number(amount),
        reason,
        idempotencyKey: key,
      });
      setRefund(result);
      setMessage("Refund accepted by Chapa; verify to confirm settlement.");
    } catch (e) {
      setMessage((e as Error)?.message ?? "Refund initiation failed.");
    } finally {
      setBusy(false);
    }
  }

  async function verify() {
    if (!refund) return;
    setBusy(true);
    try {
      const result = await paymentsApi.chapaRefundVerify(refund.id);
      setRefund(result);
      setMessage(result.message ?? `Status: ${result.status}`);
    } catch (e) {
      setMessage((e as Error)?.message ?? "Refund verification failed.");
    } finally {
      setBusy(false);
    }
  }

  if (!canRefund || transactions.length === 0) return null;

  return (
    <div className="mt-4 rounded-lg border border-gray-200 p-4 dark:border-gray-700" data-testid="chapa-refund">
      <h3 className="mb-2 flex items-center gap-2 font-semibold text-gray-800 dark:text-gray-200">
        <RotateCcw size={16} /> {t('finance.refundViaChapa')} </h3>
      <p className="mb-2 text-xs text-gray-500">
        {t('finance.availableOnlyAfterTheSale')} </p>
      <div className="flex flex-wrap items-end gap-2">
        <div className="min-w-[10rem]">
          <Input
            label={t('accounting.amountEtb')}
            type="number"
            min="0.01"
            step="0.01"
            value={amount}
            onChange={(e) => setAmount(e.target.value)}
            disabled={busy || !!refund}
          />
        </div>
        <div className="min-w-[10rem]">
          <Input
            label={t('accounting.reason')}
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            disabled={busy || !!refund}
          />
        </div>
        {!refund ? (
          <Button onClick={initiate} disabled={busy || !amount || !txRef} loading={busy}>
            {t('finance.initiateRefund')} </Button>
        ) : (
          <Button variant="outline" onClick={verify} disabled={busy} loading={busy}>
            {t('finance.verifyRefund')} </Button>
        )}
      </div>
      {refund && (
        <p className="mt-2 text-xs" role="status">{t('accounting.status')} {refund.status} {refund.chapaRefundId ? `(${refund.chapaRefundId})` : ""}</p>
      )}
      {message && <p className="mt-2 text-sm text-gray-600" role="status">{message}</p>}
    </div>
  );
}
