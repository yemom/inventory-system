"use client";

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
  const { hasPermission } = useAuth();
  const { data: chapaEnabled = false, isLoading } = useChapaEnabled();
  const [amountInput, setAmountInput] = useState<string>(amount.toFixed(2));
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const inFlight = useRef(false);
  const attemptKey = useRef<string>(newAttemptKey());

  const canCreatePayment = hasPermission("PAYMENT_CREATE");
  if (!chapaEnabled || !canCreatePayment) {
    return null; // Chapa unavailable; manual payment methods remain
  }

  const outstanding = Number.isFinite(amount) ? amount : 0;
  const chosen = Number(amountInput);

  const handleClick = async () => {
    setError(null);
    if (inFlight.current || submitting) return; // duplicate-click guard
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
    inFlight.current = true;
    setSubmitting(true);
    try {
      const result = await paymentsApi.chapaInitialize({
        saleOrderId,
        amount: Math.round(chosen * 100) / 100,
        currency,
        customerEmail,
        phoneNumber: customerPhone,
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
      const msg =
        (e as { response?: { data?: { message?: string } } })?.response?.data?.message ??
        (e as Error)?.message ??
        "Unable to start Chapa payment.";
      setError(String(msg));
    } finally {
      inFlight.current = false;
      setSubmitting(false);
      // next deliberate attempt uses a fresh idempotency key
      attemptKey.current = newAttemptKey();
    }
  };

  return (
    <div className={className} data-testid="chapa-pay">
      <div className="flex flex-wrap items-end gap-2">
        <div className="min-w-[8rem]">
          <Input
            label="Amount (ETB)"
            type="number"
            min="0.01"
            max={outstanding.toFixed(2)}
            step="0.01"
            value={amountInput}
            onChange={(e) => setAmountInput(e.target.value)}
            disabled={submitting || disabled}
            aria-label="Chapa payment amount"
          />
        </div>
        <Button
          onClick={handleClick}
          disabled={submitting || disabled || isLoading || outstanding <= 0}
          loading={submitting}
          className="gap-2"
          aria-label="Pay with Chapa"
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
      <p className="mt-1 text-xs text-gray-500">
        You'll be redirected to Chapa's secure checkout. Payment is recorded only after verification.
      </p>
    </div>
  );
}
