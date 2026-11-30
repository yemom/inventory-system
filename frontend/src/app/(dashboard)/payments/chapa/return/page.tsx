"use client";

import React, { useCallback, useEffect, useRef, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { CheckCircle, Clock, Loader2, XCircle, AlertTriangle, Receipt } from "lucide-react";

import PageHeader from "@/components/ui/PageHeader";
import { Card, CardContent } from "@/components/ui/Card";
import Button from "@/components/ui/Button";
import Badge from "@/components/ui/Badge";
import { formatCurrency } from "@/lib/utils";
import { paymentsApi, type ChapaVerificationResult } from "@/lib/api/paymentsApi";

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

/**
 * Chapa return page. The transaction reference is read safely from the query
 * string; NOTHING else is trusted - a `status` query param is never used as
 * proof. We call the authenticated backend verification endpoint once (not in
 * an uncontrolled loop); retry is explicit. Verified success comes only from
 * the backend after server-side checks against Chapa.
 */
export default function ChapaReturnPage() {
  const searchParams = useSearchParams();
  const [phase, setPhase] = useState<Phase>({ kind: "loading" });
  const verifiedOnce = useRef(false);

  // Read the transaction reference safely from any documented/known param name.
  const rawTxRef =
    searchParams.get("tx_ref") ??
    searchParams.get("trx_ref") ??
    searchParams.get("reference") ??
    null;
  const txRef = sanitizeTxRef(rawTxRef);
  // NOTE: searchParams "status" is deliberately NOT read. Never trust it.

  const verify = useCallback(async () => {
    if (!txRef) {
      setPhase({ kind: "no_reference" });
      return;
    }
    setPhase({ kind: "loading" });
    try {
      const result = await paymentsApi.chapaVerify(txRef);
      if (result.verified && result.status === "COMPLETED") {
        setPhase({ kind: "verified", result });
      } else if (result.status === "FAILED") {
        setPhase({ kind: "failed", result, message: result.message });
      } else if (result.status === "CANCELLED") {
        setPhase({ kind: "cancelled", result, message: result.message });
      } else if (result.status === "EXPIRED") {
        setPhase({ kind: "expired", result, message: result.message });
      } else if (result.status === "UNKNOWN") {
        setPhase({ kind: "failed", result, message: result.message ?? "Unknown payment status" });
      } else {
        // PENDING or not-yet-verified
        setPhase({ kind: "pending", result, message: result.message });
      }
    } catch (e) {
      const msg = (e as { response?: { data?: { message?: string } }; message?: string });
      const message = msg?.response?.data?.message ?? msg?.message;
      const status = (e as { response?: { status?: number } })?.response?.status;
      if (status === 503) {
        // Chapa verification temporarily unavailable; pending preserved; retry
        setPhase({ kind: "unavailable", message });
      } else if (status === 404) {
        setPhase({ kind: "failed", message: message ?? "Unknown transaction" });
      } else {
        setPhase({ kind: "error", message: message ?? "Could not verify payment" });
      }
    }
  }, [txRef]);

  // Verify exactly once on mount (no uncontrolled loop). Retry is explicit.
  useEffect(() => {
    if (verifiedOnce.current) return;
    verifiedOnce.current = true;
    void verify();
  }, [verify]);

  const saleId = phase.kind === "verified" || phase.kind === "pending" || phase.kind === "failed"
    || phase.kind === "cancelled" || phase.kind === "expired"
    ? phase.result?.saleOrderId
    : null;

  return (
    <div className="space-y-6">
      <PageHeader title="Chapa payment" subtitle="Verified result from StockFlow" />

      <Card>
        <CardContent className="p-6">
          {phase.kind === "loading" && (
            <div className="flex items-center gap-3 text-gray-500" role="status" aria-live="polite">
              <Loader2 className="animate-spin" size={22} />
              <span>Verifying payment with Chapa…</span>
            </div>
          )}

          {phase.kind === "no_reference" && (
            <Notice icon={<AlertTriangle className="text-amber-500" />} title="No transaction reference">
              <p className="text-sm text-gray-600">
                We couldn't find a transaction reference in the return URL. If you completed a payment,
                check the payment ledger; otherwise return to the sale and try again.
              </p>
            </Notice>
          )}

          {phase.kind === "verified" && (
            <Notice icon={<CheckCircle className="text-emerald-500" size={28} />} title="Payment verified">
              <Badge variant="success">COMPLETED</Badge>
              <dl className="mt-3 grid grid-cols-1 gap-1 text-sm sm:grid-cols-2">
                <Row label="Amount" value={formatCurrency(Number(phase.result.amount ?? 0))} />
                <Row label="Currency" value={phase.result.currency ?? "ETB"} />
                <Row label="Transaction reference" value={phase.result.txRef} />
                <Row label="Sale payment status" value={phase.result.salePaymentStatus ?? "—"} />
                <Row
                  label="Amount paid"
                  value={formatCurrency(Number(phase.result.saleAmountPaid ?? 0))}
                />
                <Row
                  label="Outstanding"
                  value={formatCurrency(Number(phase.result.saleOutstanding ?? 0))}
                />
              </dl>
            </Notice>
          )}

          {phase.kind === "pending" && (
            <Notice icon={<Clock className="text-blue-500" size={28} />} title="Payment pending">
              <Badge variant="info">PENDING</Badge>
              <p className="mt-2 text-sm text-gray-600">
                {phase.message ?? "The payment hasn't completed yet."} No payment has been recorded.
                Wait a moment and retry, or check again from the payment ledger.
              </p>
              <div className="mt-4">
                <Button variant="outline" onClick={verify}>Retry verification</Button>
              </div>
            </Notice>
          )}

          {phase.kind === "unavailable" && (
            <Notice icon={<Clock className="text-amber-500" size={28} />} title="Verification unavailable">
              <p className="text-sm text-gray-600">
                We couldn't reach Chapa to verify right now. Your payment status is preserved as pending;
                no payment was recorded. Please retry.
              </p>
              <div className="mt-4">
                <Button variant="outline" onClick={verify}>Retry verification</Button>
              </div>
            </Notice>
          )}

          {phase.kind === "cancelled" && (
            <Notice icon={<XCircle className="text-amber-500" size={28} />} title="Payment cancelled">
              <Badge variant="warning">CANCELLED</Badge>
              <p className="mt-2 text-sm text-gray-600">
                {phase.message ?? "The payment was cancelled. No payment was recorded."}
              </p>
              <div className="mt-4"><Button variant="outline" onClick={verify}>Check again</Button></div>
            </Notice>
          )}

          {phase.kind === "expired" && (
            <Notice icon={<Clock className="text-amber-500" size={28} />} title="Payment expired">
              <Badge variant="warning">EXPIRED</Badge>
              <p className="mt-2 text-sm text-gray-600">
                {phase.message ?? "The payment link expired. No payment was recorded; start a new attempt."}
              </p>
            </Notice>
          )}

          {phase.kind === "failed" && (
            <Notice icon={<XCircle className="text-red-500" size={28} />} title="Payment not completed">
              <Badge variant="danger">{phase.result?.status ?? "FAILED"}</Badge>
              <p className="mt-2 text-sm text-gray-600">
                {phase.message ?? "The payment was not verified. No payment was recorded."}
              </p>
              <div className="mt-4">
                <Button variant="outline" onClick={verify}>Check again</Button>
              </div>
            </Notice>
          )}

          {phase.kind === "error" && (
            <Notice icon={<XCircle className="text-red-500" size={28} />} title="Could not verify">
              <p className="text-sm text-gray-600">{phase.message}</p>
              <div className="mt-4">
                <Button variant="outline" onClick={verify}>Retry</Button>
              </div>
            </Notice>
          )}

          {txRef && phase.kind !== "loading" && (
            <p className="mt-4 text-xs text-gray-400">
              Reference: <span className="font-mono">{txRef}</span>
            </p>
          )}
        </CardContent>
      </Card>

      <div className="flex flex-wrap gap-3">
        {saleId != null && (
          <Link href={`/sales/${saleId}`}>
            <Button variant="outline"><Receipt size={16} /> Back to sale</Button>
          </Link>
        )}
        <Link href="/finance/payments">
          <Button variant="outline"><Receipt size={16} /> Payment ledger</Button>
        </Link>
        <Link href="/sales">
          <Button variant="ghost">Back to sales</Button>
        </Link>
      </div>
    </div>
  );
}

/** Accept only a safe, bounded reference; never trust it as authorization. */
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
