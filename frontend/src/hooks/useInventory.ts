'use client';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { inventoryApi, AdjustStockInput } from '@/lib/api/inventoryApi';

/** Shared staleTime for stock lists: fresh enough for operations, no refetch storms. */
const STOCK_STALE_TIME = 30_000;

export function useInventory() {
  return useQuery({
    queryKey: ['inventory'],
    queryFn: () => inventoryApi.listProducts(),
    staleTime: STOCK_STALE_TIME,
  });
}
export function useStockMovements() {
  return useQuery({
    queryKey: ['stock-movements'],
    queryFn: () => inventoryApi.listMovements(),
    staleTime: STOCK_STALE_TIME,
  });
}
export function useLowStock() {
  return useQuery({
    queryKey: ['low-stock'],
    queryFn: () => inventoryApi.getLowStock(),
    staleTime: STOCK_STALE_TIME,
  });
}
export function useTransfers() {
  return useQuery({
    queryKey: ['transfers'],
    queryFn: () => inventoryApi.listTransfers(),
    staleTime: STOCK_STALE_TIME,
  });
}
export function useStockAdjust() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: AdjustStockInput) => inventoryApi.adjust(input),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['inventory'] });
      void qc.invalidateQueries({ queryKey: ['stock-movements'] });
      void qc.invalidateQueries({ queryKey: ['low-stock'] });
      void qc.invalidateQueries({ queryKey: ['transfers'] });
      void qc.invalidateQueries({ queryKey: ['products'] });
    },
  });
}
