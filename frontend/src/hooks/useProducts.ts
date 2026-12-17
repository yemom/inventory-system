'use client';

import {
  useQuery,
  useMutation,
  useQueryClient,
} from '@tanstack/react-query';

import { productsApi, type CreateProductRequest } from '@/lib/api/productsApi';

export function useProducts(warehouseId?: number, enabled = true) {
  return useQuery({
    queryKey: ['products', warehouseId ?? 'all'],
    queryFn: () =>
      productsApi.list(
        warehouseId !== undefined ? { warehouseId, active: true } : undefined,
      ),
    enabled,
  });
}

export function useProduct(id: string | number) {
  return useQuery({
    queryKey: ['products', id],
    queryFn: () => productsApi.get(id),
    enabled: !!id,
  });
}

export function useCreateProduct() {
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: (data: CreateProductRequest) => productsApi.create(data),

    onSuccess: () => {
      queryClient.invalidateQueries({
        queryKey: ['products'],
      });

      queryClient.invalidateQueries({
        queryKey: ['inventory'],
      });
    },
  });
}

export function useUpdateProduct() {
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: ({
      id,
      data,
    }: {
      id: string | number;
      data: Partial<CreateProductRequest>;
    }) => productsApi.update(id, data),

    onSuccess: () => {
      queryClient.invalidateQueries({
        queryKey: ['products'],
      });

      queryClient.invalidateQueries({
        queryKey: ['inventory'],
      });
    },
  });
}

export function useDeleteProduct() {
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: (id: string | number) =>
      productsApi.delete(id),

    onSuccess: () => {
      queryClient.invalidateQueries({
        queryKey: ['products'],
      });

      queryClient.invalidateQueries({
        queryKey: ['inventory'],
      });
    },
  });
}