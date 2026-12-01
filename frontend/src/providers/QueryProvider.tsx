'use client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ReactNode, useEffect, useState } from 'react';
import { SESSION_EXPIRED_EVENT } from '@/lib/api/apiClient';

const NON_RETRYABLE_CLIENT_STATUSES = new Set([400, 401, 403, 404, 409, 422]);

export function shouldRetryQueryFailure(failureCount: number, error: unknown): boolean {
  const status = (error as { response?: { status?: number } })?.response?.status;
  if (typeof status === 'number' && NON_RETRYABLE_CLIENT_STATUSES.has(status)) {
    return false;
  }
  return failureCount < 2;
}

export default function QueryProvider({ children }: { children: ReactNode }) {
  const [queryClient] = useState(() => new QueryClient({
    defaultOptions: {
      queries: {
        // Data is considered fresh for 60 seconds — no refetch within this window
        staleTime: 60 * 1000,
        // Keep unused data in cache for 10 minutes
        gcTime: 10 * 60 * 1000,
        // Retry transient/server failures up to twice; never retry deterministic 4xx client errors
        retry: shouldRetryQueryFailure,
        retryDelay: (attemptIndex) => Math.min(1000 * 2 ** attemptIndex, 10000),
        // Don't refetch on window focus — reduces unnecessary requests
        refetchOnWindowFocus: false,
        // Refetch on reconnect if data is stale
        refetchOnReconnect: true,
        // Refetch on mount if data is stale
        refetchOnMount: true,
      },
    },
  }));

  useEffect(() => {
    const clearCache = () => {
      queryClient.clear();
    };
    window.addEventListener(SESSION_EXPIRED_EVENT, clearCache);
    window.addEventListener('stockflow:logout', clearCache);
    return () => {
      window.removeEventListener(SESSION_EXPIRED_EVENT, clearCache);
      window.removeEventListener('stockflow:logout', clearCache);
    };
  }, [queryClient]);

  return <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>;
}
