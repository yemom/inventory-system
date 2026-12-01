/**
 * Inventory API contract regression tests.
 *
 * The reported HTTP 409 came from an adjustment form that omitted warehouseId
 * while two active warehouses existed. The transfer form posted a single
 * `TRANSFER` movement to /movements, crediting the destination without ever
 * debiting the source. These tests pin the corrected contract.
 */
const mockPost = jest.fn();
const mockFetchAllPages = jest.fn();

jest.mock('@/lib/api/apiClient', () => ({
  __esModule: true,
  default: {
    post: (...args: unknown[]) => mockPost(...args),
    get: jest.fn(),
  },
  fetchAllPages: (...args: unknown[]) => mockFetchAllPages(...args),
  SESSION_EXPIRED_EVENT: 'stockflow:session-expired',
}));

import { inventoryApi } from '@/lib/api/inventoryApi';

beforeEach(() => {
  mockPost.mockReset();
  mockFetchAllPages.mockReset();
});

describe('inventoryApi.adjust', () => {
  it('sends the warehouse and the separate business reason', async () => {
    mockPost.mockResolvedValue({ data: { data: { id: 1, status: 'PENDING' } } });

    await inventoryApi.adjust({
      productId: 9,
      warehouseId: 2,
      qty: -3,
      note: 'Three units damaged in transit',
      reason: 'Damage',
    });

    expect(mockPost).toHaveBeenCalledWith('/inventory/movements', {
      productId: 9,
      warehouseId: 2,
      type: 'ADJUSTMENT',
      quantity: -3,
      reference: undefined,
      reason: 'Damage',
      notes: 'Three units damaged in transit',
    });
  });

  it('preserves a reason when the form only offers a free-text note', async () => {
    mockPost.mockResolvedValue({ data: { data: { id: 2 } } });

    await inventoryApi.adjust({
      productId: 4,
      warehouseId: 1,
      qty: 5,
      note: 'Found during count',
    });

    const body = mockPost.mock.calls[0][1];
    expect(body.reason).toBe('Found during count');
    expect(body.warehouseId).toBe(1);
  });
});

describe('inventoryApi.transfer', () => {
  it('uses the atomic two-leg transfer endpoint with both warehouses', async () => {
    const legs = [{ id: 10 }, { id: 11 }];
    mockPost.mockResolvedValue({ data: { data: legs } });

    const result = await inventoryApi.transfer({
      productId: 8,
      warehouseId: 1,
      destinationWarehouseId: 2,
      type: 'TRANSFER',
      quantity: 4,
      reference: 'TR-123',
      reason: 'Rebalancing',
    });

    expect(mockPost).toHaveBeenCalledWith('/inventory/movements/transfer', {
      productId: 8,
      warehouseId: 1,
      destinationWarehouseId: 2,
      type: 'TRANSFER',
      quantity: 4,
      reference: 'TR-123',
      reason: 'Rebalancing',
    });
    expect(result).toEqual(legs);
  });
});

describe('inventoryApi.listTransfers', () => {
  it('shows both legs of a real transfer, not just the legacy type', async () => {
    mockFetchAllPages.mockResolvedValue([
      { id: 1, type: 'TRANSFER_OUT' },
      { id: 2, type: 'TRANSFER_IN' },
      { id: 3, type: 'PURCHASE_RECEIPT' },
      { id: 4, type: 'TRANSFER' }, // legacy one-legged rows stay visible
    ]);

    const transfers = await inventoryApi.listTransfers();
    expect(transfers.map((t) => t.id)).toEqual([1, 2, 4]);
  });
});
