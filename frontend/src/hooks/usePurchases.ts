'use client';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { purchasesApi } from '@/lib/api/purchasesApi';

export function usePurchases() {
  return useQuery({ queryKey: ['purchases'], queryFn: () => purchasesApi.list() });
}
export function usePurchase(id: string) {
  return useQuery({ queryKey: ['purchases', id], queryFn: () => purchasesApi.get(id), enabled: !!id });
}
export function useCreatePurchase() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (data: any) => purchasesApi.create(data),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['purchases'] }),
  });
}
export function useUpdatePurchase() {
  const qc = useQueryClient();
  return useMutation({ mutationFn: ({ id, data }: { id: string; data: any }) => purchasesApi.update(id, data), onSuccess: () => qc.invalidateQueries({ queryKey: ['purchases'] }) });
}

function invalidatePurchaseData(qc: ReturnType<typeof useQueryClient>) {
  qc.invalidateQueries({ queryKey: ['purchases'] });
  qc.invalidateQueries({ queryKey: ['payments'] });
  qc.invalidateQueries({ queryKey: ['finance'] });
  qc.invalidateQueries({ queryKey: ['report'] });
  qc.invalidateQueries({ queryKey: ['dashboard'] });
  qc.invalidateQueries({ queryKey: ['products'] });
  qc.invalidateQueries({ queryKey: ['inventory'] });
}

export function useApprovePurchase() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, note }: { id: string | number; note?: string }) =>
      purchasesApi.approve(id, note),
    onSuccess: () => invalidatePurchaseData(qc),
  });
}

export function useReceivePurchase() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: string | number) => purchasesApi.receive(id),
    onSuccess: () => invalidatePurchaseData(qc),
  });
}

export function useCancelPurchase() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, reason }: { id: string | number; reason?: string }) =>
      purchasesApi.cancel(id, reason),
    onSuccess: () => invalidatePurchaseData(qc),
  });
}
