'use client';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { salesApi } from '@/lib/api/salesApi';

export function useSales() {
  return useQuery({ queryKey: ['sales'], queryFn: () => salesApi.list() });
}
export function useSale(id: string) {
  return useQuery({ queryKey: ['sales', id], queryFn: () => salesApi.get(id), enabled: !!id });
}
export function useCreateSale() {
  const qc = useQueryClient();
  return useMutation({ mutationFn: (data: any) => salesApi.create(data), onSuccess: () => qc.invalidateQueries({ queryKey: ['sales'] }) });
}

// Sales are immutable: there is no update or delete on /api/v1/sales/{id}.
// Use the void/refund approval workflow instead (POST /api/v1/sales/{id}/void-*,
// POST /api/v1/sales/{id}/refund-*).
