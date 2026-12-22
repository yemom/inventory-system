"use client";
import { useLocale } from '@/i18n';

import React, { useCallback, useEffect, useRef, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { CheckCircle, Clock, Loader2, XCircle, AlertTriangle, Receipt, ShoppingCart } from "lucide-react";

import PageHeader from "@/components/ui/PageHeader";
import { Card, CardContent } from "@/components/ui/Card";
import Button from "@/components/ui/Button";
import Badge from "@/components/ui/Badge";
import { formatCurrency } from "@/lib/utils";
import { paymentsApi, type ChapaVerificationResult } from "@/lib/api/paymentsApi";

const POS_PENDING_CHAPA_KEY = "stockflow_pos_pending_chapa";
const MAX_PENDING_POLLS = 6;
const PENDING_POLL_DELAY_MS = 5000;

type Phase =
  | { kind: "loading" }
  | { kind: "verified"; result: ChapaVerificationResult }
  | { kind: "pending"; result?: ChapaVerificationResult; message?: string }
  | { kind: "failed"; result?: ChapaVerificationResult; message?: string }
  | { kind: "cancelled"; result?: ChapaVerificationResult; message?: string }
  | { kind: "expired"; result?: ChapaVerificationResult; message?: string }
  | { kind: "unavailable"; message?: string }
  | { kind: "error"; message?: string }
  | { kind: "no_reference" };

function clearPendingPosCheckout() {
  try {
    if (typeof window !== "undefined" && window.sessionStorage) {
      window.sessionStorage.removeItem(POS_PENDING_CHAPA_KEY);
    }
  } catch {
    // ignore storage errors
  }
}

/**
 * Chapa return page. The transaction reference is read safely from the query
 * string; NOTHING else is trusted - a `status` query param is never used as
 * proof. We call the authenticated backend verification endpoint once on mount
 * and perform bounded background refreshes while PENDING; retry is explicit.
 */
export default function ChapaReturnPage() {
  const { t } = useLocale();
  const searchParams = useSearchParams();
  const [phase, setPhase] = useState<Phase>({ kind: "loading" });
  const verifiedOnce = useRef(false);
  const pollCount = useRef(0);

  const rawTxRef =
    searchParams.get("tx_ref") ??
    searchParams.get("trx_ref") ??
    searchParams.get("reference") ??
    null;
  const txRef = sanitizeTxRef(rawTxRef);

  const verify = useCallback(async () => {
    if (!txRef) {
      setPhase({ kind: "no_reference" });
      return;
    }
    setPhase({ kind: "loading" });
    try {
      const result = await paymentsApi.chapaVerify(txRef);
      if (result.verified && result.status === "COMPLETED") {
        clearPendingPosCheckout();
        setPhase({ kind: "verified", result });
      } else if (result.status === "FAILED") {
        clearPendingPosCheckout();
        setPhase({ kind: "failed", result, message: result.message });
      } else if (result.status === "CANCELLED") {
        clearPendingPosCheckout();
        setPhase({ kind: "cancelled", result, message: result.message });
      } else if (result.status === "EXPIRED") {
        clearPendingPosCheckout();
        setPhase({ kind: "expired", result, message: result.message });
      } else if (result.status === "UNKNOWN") {
        setPhase({ kind: "failed", result, message: result.message ?? "Unknown payment status" });
      } else {
        setPhase({ kind: "pending", result, message: result.message });
      }
    } catch (e) {
      const msg = (e as { response?: { data?: { message?: string } }; message?: string });
      const message = msg?.response?.data?.message ?? msg?.message;
      const status = (e as { response?: { status?: number } })?.response?.status;
      if (status === 503) {
        setPhase({ kind: "unavailable", message });
      } else if (status === 404) {
        setPhase({ kind: "failed", message: message ?? "Unknown transaction" });
      } else {
        setPhase({ kind: "error", message: message ?? "Could not verify payment" });
      }
    }
  }, [txRef]);

  useEffect(() => {
    if (verifiedOnce.current) return;
    verifiedOnce.current = true;
    void verify();
  }, [verify]);

  // Bounded refresh while payment is still pending (e.g., waiting for Chapa settlement/webhook)
  useEffect(() => {
    if (phase.kind !== "pending" || !txRef || pollCount.current >= MAX_PENDING_POLLS) {
      return;
    }
    const timer = window.setTimeout(() => {
      pollCount.current += 1;
      void verify();
    }, PENDING_POLL_DELAY_MS);
    return () => window.clearTimeout(timer);
  }, [phase.kind, txRef, verify]);

  const saleId = phase.kind === "verified" || phase.kind === "pending" || phase.kind === "failed"
    || phase.kind === "cancelled" || phase.kind === "expired"
    ? phase.result?.saleOrderId
    : null;

  return (
    <div className="space-y-6">
      <PageHeader title={t('finance.chapaPayment')} subtitle={t('finance.verifiedResultFromStockflow')} />

      <Card>
        <CardContent className="p-6">
          {phase.kind === "loading" && (
            <div className="flex items-center gap-3 text-gray-500" role="status" aria-live="polite">
              <Loader2 className="animate-spin" size={22} />
              <span>{t('finance.verifyingPaymentWithChapa')}</span>
            </div>
          )}

          {phase.kind === "no_reference" && (
            <Notice icon={<AlertTriangle className="text-amber-500" />} title={t('finance.noTransactionReference')}>
              <p className="text-sm text-gray-600">
                {t('finance.weCouldntFindATransaction')} </p>
            </Notice>
          )}

          {phase.kind === "verified" && (
            phase.result.reconciliationRequired ? (
              <Notice icon={<AlertTriangle className="text-amber-500" size={28} />} title={t('finance.paymentReceivedReconciliationRequired')}>
                <Badge variant="warning">{t('finance.reconciliationRequired')}</Badge>
                <p className="mt-2 text-sm text-amber-700 dark:text-amber-300">
                  {phase.result.reconciliationNote ??
                    "Payment was verified after the stock reservation expired and required stock was no longer available. Do not dispense goods; issue a refund or resolve manually."}
                </p>
                <dl className="mt-3 grid grid-cols-1 gap-1 text-sm sm:grid-cols-2">
                  <Row label={t('finance.amountCaptured')} value={formatCurrency(Number(phase.result.amount ?? 0))} />
                  <Row label={t('finance.currency')} value={phase.result.currency ?? "ETB"} />
                  <Row label={t('finance.transactionReference')} value={phase.result.txRef} />
                  <Row label={t('finance.salePaymentStatus')} value={phase.result.salePaymentStatus ?? "—"} />
                </dl>
              </Notice>
            ) : (
              <Notice icon={<CheckCircle className="text-emerald-500" size={28} />} title={t('finance.paymentVerified')}>
                <Badge variant="success">{t('finance.completed')}</Badge>
                <dl className="mt-3 grid grid-cols-1 gap-1 text-sm sm:grid-cols-2">
                  <Row label={t('common.amount')} value={formatCurrency(Number(phase.result.amount ?? 0))} />
                  <Row label={t('finance.currency')} value={phase.result.currency ?? "ETB"} />
                  <Row label={t('finance.transactionReference')} value={phase.result.txRef} />
                  <Row label={t('finance.salePaymentStatus')} value={phase.result.salePaymentStatus ?? "—"} />
                  <Row
                    label={t('finance.amountPaid')}
                    value={formatCurrency(Number(phase.result.saleAmountPaid ?? 0))}
                  />
                  <Row
                    label={t('finance.outstanding')}
                    value={formatCurrency(Number(phase.result.saleOutstanding ?? 0))}
                  />
                </dl>
              </Notice>
            )
          )}

          {phase.kind === "pending" && (
            <Notice icon={<Clock className="text-blue-500" size={28} />} title={t('finance.paymentPending')}>
              <Badge variant="info">{t('finance.pending')}</Badge>
              <p className="mt-2 text-sm text-gray-600">
                {phase.message ?? "The payment hasn't completed yet."} {t('finance.noPaymentHasBeenRecorded')} </p>
              <div className="mt-4">
                <Button variant="outline" onClick={verify}>{t('finance.retryVerification')}</Button>
              </div>
            </Notice>
          )}

          {phase.kind === "unavailable" && (
            <Notice icon={<Clock className="text-amber-500" size={28} />} title={t('finance.verificationUnavailable')}>
              <p className="text-sm text-gray-600">
                {t('finance.weCouldntReachChapaTo')} </p>
              <div className="mt-4">
                <Button variant="outline" onClick={verify}>{t('finance.retryVerification')}</Button>
              </div>
            </Notice>
          )}

          {phase.kind === "cancelled" && (
            <Notice icon={<XCircle className="text-amber-500" size={28} />} title={t('finance.paymentCancelled')}>
              <Badge variant="warning">{t('finance.cancelled')}</Badge>
              <p className="mt-2 text-sm text-gray-600">
                {phase.message ?? "The payment was cancelled. No payment was recorded and reserved stock was released."}
              </p>
              <div className="mt-4"><Button variant="outline" onClick={verify}>{t('finance.checkAgain')}</Button></div>
            </Notice>
          )}

          {phase.kind === "expired" && (
            <Notice icon={<Clock className="text-amber-500" size={28} />} title={t('finance.paymentExpired')}>
              <Badge variant="warning">{t('finance.expired')}</Badge>
              <p className="mt-2 text-sm text-gray-600">
                {phase.message ?? "The payment link expired. No payment was recorded and reserved stock was released; start a new attempt."}
              </p>
            </Notice>
          )}

          {phase.kind === "failed" && (
            <Notice icon={<XCircle className="text-red-500" size={28} />} title={t('finance.paymentNotCompleted')}>
              <Badge variant="danger">{phase.result?.status ?? "FAILED"}</Badge>
              <p className="mt-2 text-sm text-gray-600">
                {phase.message ?? "The payment was not verified. No payment was recorded and reserved stock was released."}
              </p>
              <div className="mt-4">
                <Button variant="outline" onClick={verify}>{t('finance.checkAgain')}</Button>
              </div>
            </Notice>
          )}

          {phase.kind === "error" && (
            <Notice icon={<XCircle className="text-red-500" size={28} />} title={t('finance.couldNotVerify')}>
              <p className="text-sm text-gray-600">{phase.message}</p>
              <div className="mt-4">
                <Button variant="outline" onClick={verify}>{t('common.retry')}</Button>
              </div>
            </Notice>
          )}

          {txRef && phase.kind !== "loading" && (
            <p className="mt-4 text-xs text-gray-500">
              {t('finance.reference')} <span className="font-mono">{txRef}</span>
            </p>
          )}
        </CardContent>
      </Card>

      <div className="flex flex-wrap gap-3">
        <Link href="/sales/pos">
          <Button variant="primary"><ShoppingCart size={16} /> {t('finance.backToPos')}</Button>
        </Link>
        {saleId != null && (
          <Link href={`/sales/${saleId}`}>
            <Button variant="outline"><Receipt size={16} /> {t('finance.backToSale')}</Button>
          </Link>
        )}
        <Link href="/finance/payments">
          <Button variant="outline"><Receipt size={16} /> {t('finance.paymentLedger')}</Button>
        </Link>
        <Link href="/sales">
          <Button variant="ghost">{t('finance.backToSales')}</Button>
        </Link>
      </div>
    </div>
  );
}

function sanitizeTxRef(value: string | null): string | null {
  if (!value) return null;
  const trimmed = value.trim();
  if (trimmed.length === 0 || trimmed.length > 128) return null;
  if (!/^[A-Za-z0-9._-]+$/.test(trimmed)) return null;
  return trimmed;
}

function Notice({ icon, title, children }: { icon: React.ReactNode; title: string; children: React.ReactNode }) {
  return (
    <div className="flex items-start gap-3">
      <span aria-hidden="true">{icon}</span>
      <div>
        <h2 className="text-lg font-semibold text-gray-900 dark:text-gray-100">{title}</h2>
        {children}
      </div>
    </div>
  );
}

function Row({ label, value }: { label: string; value: React.ReactNode }) {
  return (
    <div className="flex justify-between gap-4 border-b border-gray-100 py-1 dark:border-gray-800">
      <dt className="text-gray-500">{label}</dt>
      <dd className="font-medium text-gray-900 dark:text-gray-100">{value}</dd>
    </div>
  );
}
