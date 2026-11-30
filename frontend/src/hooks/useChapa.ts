'use client';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { paymentsApi, type ChapaInitializeRequest } from '@/lib/api/paymentsApi';

/**
 * Whether Chapa sandbox payments are enabled. Chapa is off => the option is
 * unavailable; manual payment methods are unaffected. Falls back to the
 * NEXT_PUBLIC_CHAPA_ENABLED env when the status call is unavailable.
 */
export function useChapaEnabled() {
  const envFallback = process.env.NEXT_PUBLIC_CHAPA_ENABLED === 'true';
  return useQuery({
    queryKey: ['chapa', 'status'],
    queryFn: () => paymentsApi.chapaStatus(),
    staleTime: 30_000,
    retry: false,
    select: (s) => s.enabled,
    placeholderData: { enabled: envFallback, mode: 'sandbox', currency: 'ETB' },
  });
}

/** Initialize a Chapa payment; on success the caller redirects to checkoutUrl. */
export function useChapaInitialize() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (data: ChapaInitializeRequest) => paymentsApi.chapaInitialize(data),
    // No automatic retry: a retried POST could create a second checkout.
    retry: false,
    onSettled: () => {
      qc.invalidateQueries({ queryKey: ['payments'] });
    },
  });
}
