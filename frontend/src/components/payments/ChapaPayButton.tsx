"use client";
import { useLocale } from '@/i18n';

import React, { useRef, useState } from "react";
import { CreditCard } from "lucide-react";

import Button from "@/components/ui/Button";
import Input from "@/components/ui/Input";
import { paymentsApi } from "@/lib/api/paymentsApi";
import { isSafeChapaCheckoutUrl } from "@/lib/payments/chapaCheckoutUrl";
import { useChapaEnabled } from "@/hooks/useChapa";
import { useAuth } from "@/lib/auth/AuthProvider";

function newAttemptKey(): string {
  return typeof crypto !== "undefined" && "randomUUID" in crypto
    ? "chapa-" + crypto.randomUUID()
    : "chapa-" + Date.now() + "-" + Math.random().toString(36).slice(2);
}

function attemptStorageKey(saleOrderId: string | number): string {
  return `stockflow_chapa_attempt_${saleOrderId}`;
}

function loadOrCreateAttemptKey(saleOrderId: string | number): string {
  const storageKey = attemptStorageKey(saleOrderId);
  try {
    if (typeof window !== "undefined") {
      const saved = window.sessionStorage.getItem(storageKey);
      if (saved) return saved;
      const created = newAttemptKey();
      window.sessionStorage.setItem(storageKey, created);
      return created;
    }
  } catch {
    // Session storage may be blocked; the in-memory key still protects clicks.
  }
  return newAttemptKey();
}

/**
 * "Pay with Chapa" for an existing sale. Creates a Chapa sandbox checkout
 * (server-validated) and redirects to Chapa's real hosted checkout. Nothing
 * is marked paid here; payment completes only after server-side verification
 * on the return page. Supports partial payments when `maxAmount` permits.
 */
export default function ChapaPayButton({
  saleOrderId,
  amount,
  currency = "ETB",
  customerEmail,
  customerPhone,
  disabled,
  className,
}: {
  saleOrderId: string | number;
  /** Default amount to pay (e.g. outstanding); user may reduce for a partial payment. */
  amount: number;
  currency?: string;
  customerEmail?: string;
  customerPhone?: string;
  disabled?: boolean;
  className?: string;
}) {
  const { t } = useLocale();
  const { hasPermission } = useAuth();
  const { data: chapaEnabled = false, isLoading } = useChapaEnabled();
  const [amountInput, setAmountInput] = useState<string>(amount.toFixed(2));
  const [phoneInput, setPhoneInput] = useState<string>(customerPhone ?? "");
  const [emailInput, setEmailInput] = useState<string>(customerEmail ?? "");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [transactionReference, setTransactionReference] = useState<string | null>(null);
  const [reconciliationNeeded, setReconciliationNeeded] = useState(false);
  const inFlight = useRef(false);
  const attemptKey = useRef<string>(loadOrCreateAttemptKey(saleOrderId));

  const canCreatePayment = hasPermission("PAYMENT_CREATE");
  if (!chapaEnabled || !canCreatePayment) {
    return null; // Chapa unavailable; manual payment methods remain
  }

  const outstanding = Number.isFinite(amount) ? amount : 0;
  const chosen = Number(amountInput);

  const handleClick = async () => {
    setError(null);
    if (inFlight.current || submitting) return; // duplicate-click guard
    if (transactionReference) {
      setError("This checkout has a transaction reference. Reconcile it before starting another payment.");
      return;
    }
    if (!Number.isFinite(chosen) || chosen <= 0) {
      setError("Enter a positive amount.");
      return;
    }
    if (chosen > outstanding + 1e-9) {
      setError(`Amount cannot exceed the outstanding balance of ${outstanding.toFixed(2)}.`);
      return;
    }
    if (currency !== "ETB") {
      setError("Only ETB is supported for Chapa in this flow.");
      return;
    }
    const rawPhone = phoneInput.trim();
    const rawEmail = emailInput.trim();
    let normalizedPhone: string | undefined;
    if (rawPhone) {
      let digits = rawPhone.replace(/[\s()-]/g, "");
      if (digits.startsWith("+251")) digits = `0${digits.slice(4)}`;
      else if (digits.startsWith("251")) digits = `0${digits.slice(3)}`;
      if (!/^0[79]\d{8}$/.test(digits)) {
        setError("Enter a valid Ethiopian phone number (09XXXXXXXX or 07XXXXXXXX).");
        return;
      }
      normalizedPhone = digits;
    }
    if (rawEmail && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(rawEmail)) {
      setError("Enter a valid customer email address.");
      return;
    }
    inFlight.current = true;
    setSubmitting(true);
    let keepAttemptKey = false;
    try {
      const result = await paymentsApi.chapaInitialize({
        saleOrderId,
        amount: Math.round(chosen * 100) / 100,
        currency,
        customerEmail: rawEmail || undefined,
        phoneNumber: normalizedPhone,
        // stable per-sale-amount key prevents duplicate checkouts on re-click
        // Per-attempt key: double-clicks within THIS attempt share it; a deliberate
        // retry uses a NEW key so failed/expired attempts are not blocked. Backend
        // re-authorizes and matches params; key is not authorization.
        idempotencyKey: attemptKey.current,
      });
      const url = result?.checkoutUrl;
      if (!isSafeChapaCheckoutUrl(url)) {
        throw new Error("Chapa did not return a valid checkout URL");
      }
      window.location.assign(url); // real Chapa hosted checkout; no fake page
    } catch (e) {
      const failure = e as {
        response?: { status?: number; data?: { message?: string; code?: string; requestId?: string; transactionReference?: string }; headers?: Record<string, string> };
        config?: { headers?: Record<string, string> };
        request?: unknown;
        message?: string;
      };
      const body = failure.response?.data;
      const requestId = body?.requestId ?? failure.response?.headers?.["x-request-id"]
        ?? failure.config?.headers?.["X-Request-ID"] ?? failure.config?.headers?.["x-request-id"];
      const ambiguous = body?.code === "CHAPA_RECONCILIATION_REQUIRED"
        || (!failure.response && Boolean(failure.request))
        || Boolean(failure.response?.status && failure.response.status >= 500
          && body?.code !== "CHAPA_NOT_CONFIGURED" && body?.code !== "CHAPA_PROVIDER_CONFIGURATION");
      if (ambiguous) {
        keepAttemptKey = true;
        setReconciliationNeeded(true);
        setTransactionReference(body?.transactionReference ?? null);
        setError(`We could not confirm whether Chapa created checkout. Do not start another payment yet.${body?.transactionReference ? ` Transaction ${body.transactionReference}.` : " Retry only to resolve this same request."}${requestId ? ` Request ID ${requestId}.` : ""}`);
      } else {
        const categoryMessage = body?.code === "CHAPA_NOT_CONFIGURED" || body?.code === "CHAPA_PROVIDER_CONFIGURATION"
          ? "Chapa is unavailable or needs merchant configuration. No payment was confirmed."
          : body?.message ?? failure.message ?? "Unable to start Chapa payment.";
        setError(`${categoryMessage}${requestId && !categoryMessage.includes(requestId) ? ` (Request ID: ${requestId})` : ""}`);
      }
    } finally {
      inFlight.current = false;
      setSubmitting(false);
      // Keep the key after an ambiguous outcome so a deliberate replay resolves
      // this same attempt. A confirmed rejection starts a fresh attempt.
      if (!keepAttemptKey) {
        attemptKey.current = newAttemptKey();
        try {
          window.sessionStorage.setItem(attemptStorageKey(saleOrderId), attemptKey.current);
        } catch {
          // The in-memory key remains valid if storage is unavailable.
        }
      }
    }
  };

  const reconcile = async () => {
    if (!transactionReference || submitting) return;
    setSubmitting(true);
    try {
      const result = await paymentsApi.chapaReconcile(transactionReference);
      if (result.verified && result.status === "COMPLETED") {
        setReconciliationNeeded(false);
        setError("Payment verified successfully. The sale payment is now recorded.");
      } else {
        setError(result.message ?? `Payment status is ${result.status}. No new checkout was started.`);
      }
    } catch (e) {
      const failure = e as { response?: { data?: { message?: string; requestId?: string } }; message?: string };
      const requestId = failure.response?.data?.requestId;
      setError(`${failure.response?.data?.message ?? failure.message ?? "Could not reconcile this payment."}${requestId ? ` (Request ID: ${requestId})` : ""}`);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className={className} data-testid="chapa-pay">
      <div className="flex flex-wrap items-end gap-2">
        <div className="min-w-[8rem]">
          <Input
            label={t('accounting.amountEtb')}
            type="number"
            min="0.01"
            max={outstanding.toFixed(2)}
            step="0.01"
            value={amountInput}
            onChange={(e) => setAmountInput(e.target.value)}
            disabled={submitting || disabled}
            aria-label={t('finance.chapaPaymentAmount')}
          />
        </div>
        <div className="min-w-[11rem]">
          <Input
            label={t('finance.customerPhone')}
            type="tel"
            placeholder={t('finance.k09xxxxxxxxOr07xxxxxxxx')}
            value={phoneInput}
            onChange={(e) => setPhoneInput(e.target.value)}
            disabled={submitting || disabled}
            aria-label={t('POS.chapaCustomerPhone')}
          />
        </div>
        <div className="min-w-[12rem]">
          <Input
            label={t('finance.customerEmailOptional')}
            type="email"
            placeholder="customer@example.com"
            value={emailInput}
            onChange={(e) => setEmailInput(e.target.value)}
            disabled={submitting || disabled}
            aria-label={t('POS.chapaCustomerEmail')}
          />
        </div>
        <Button
          onClick={handleClick}
          disabled={submitting || disabled || isLoading || outstanding <= 0}
          loading={submitting}
          className="gap-2"
          aria-label={t('sales.payWithChapa')}
        >
          <CreditCard size={16} />
          {submitting ? "Starting checkout…" : "Pay with Chapa"}
        </Button>
      </div>
      {error && (
        <p role="alert" className="mt-2 text-sm text-red-600">
          {error}
        </p>
      )}
      {reconciliationNeeded && transactionReference && (
        <Button type="button" variant="outline" onClick={() => void reconcile()} disabled={submitting} className="mt-2">
          {t('finance.reconcileExistingCheckout')} </Button>
      )}
      <p className="mt-1 text-xs text-gray-500">
        {t('finance.youllBeRedirectedToChapas')} </p>
    </div>
  );
}
