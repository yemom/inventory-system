import apiClient from './apiClient';

export interface Bom {
  id: number;
  productId: number;
  productName: string;
  productSku: string;
  version: number;
  name: string;
  batchSize: number;
  status: string;
  items: Array<{
    id: number;
    componentProductId: number;
    componentName: string;
    componentSku: string;
    quantity: number;
    notes?: string;
  }>;
}

export interface ProductionOrder {
  id: number;
  orderNumber: string;
  bomId: number;
  bomName: string;
  productId: number;
  productName: string;
  productSku: string;
  warehouseId: number;
  warehouseName: string;
  targetQuantity: number;
  completedQuantity: number;
  status: string;
  expectedDate?: string;
  totalMaterialCost: number;
  materials: Array<{
    id: number;
    componentProductId: number;
    componentName: string;
    componentSku: string;
    requiredQuantity: number;
    unitCost: number;
  }>;
  createdAt: string;
  completedAt?: string;
}

const data = <T>(response: { data: { data: T } }) => response.data.data;

export const manufacturingApi = {
  boms: async () => data<Bom[]>(await apiClient.get('/manufacturing/boms')),
  createBom: async (request: {
    productId: number;
    name: string;
    batchSize: number;
    items: Array<{ componentProductId: number; quantity: number; notes?: string }>;
  }) => data<Bom>(await apiClient.post('/manufacturing/boms', request)),
  orders: async () => data<ProductionOrder[]>(await apiClient.get('/manufacturing/orders')),
  createOrder: async (request: {
    bomId: number;
    warehouseId: number;
    quantity: number;
    expectedDate?: string;
    idempotencyKey: string;
  }) => data<ProductionOrder>(await apiClient.post('/manufacturing/orders', request)),
  startOrder: async (id: number) =>
    data<ProductionOrder>(await apiClient.post(`/manufacturing/orders/${id}/start`)),
  completeOrder: async (id: number) =>
    data<ProductionOrder>(await apiClient.post(`/manufacturing/orders/${id}/complete`)),
  cancelOrder: async (id: number) =>
    data<ProductionOrder>(await apiClient.post(`/manufacturing/orders/${id}/cancel`)),
};
