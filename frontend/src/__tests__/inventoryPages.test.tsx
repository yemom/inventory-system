/**
 * Inventory page regression tests.
 *
 * Proves that the adjustment dialog sends a warehouse (fixing the observed
 * 409 WAREHOUSE_REQUIRED), reports a pending movement honestly, and that the
 * transfer dialog calls the atomic two-leg endpoint rather than posting a
 * one-sided movement.
 */
const mockMutate = jest.fn();
const mockTransfer = jest.fn();
const mockToast = jest.fn();
const mockInvalidate = jest.fn().mockResolvedValue(undefined);
const mockFetchAllPages = jest.fn();

jest.mock('@/hooks/useInventory', () => ({
  useInventory: () => ({
    data: [
      { id: 9, name: 'Printer Paper', sku: 'PP-1', quantity: 20, unit: 'pcs', reorderLevel: 5 },
    ],
    isLoading: false,
    error: null,
    refetch: jest.fn(),
  }),
  useStockMovements: () => ({ data: [], isLoading: false, error: null, refetch: jest.fn() }),
  useTransfers: () => ({ data: [], isLoading: false, error: null, refetch: jest.fn() }),
  useStockAdjust: () => ({ mutateAsync: mockMutate, isPending: false }),
}));

jest.mock('@/hooks/useWarehouses', () => ({
  useWarehouses: () => ({
    data: [
      { id: 1, name: 'Main Warehouse', active: true },
      { id: 2, name: 'Branch Warehouse', active: true },
    ],
    isLoading: false,
    error: null,
    refetch: jest.fn(),
  }),
}));

jest.mock('@/components/ui/ToastProvider', () => ({
  useToast: () => ({ toast: mockToast }),
}));

jest.mock('@tanstack/react-query', () => ({
  useQueryClient: () => ({ invalidateQueries: mockInvalidate }),
}));

jest.mock('@/lib/api/apiClient', () => ({
  __esModule: true,
  default: { get: jest.fn(), post: jest.fn() },
  fetchAllPages: (...args: unknown[]) => mockFetchAllPages(...args),
  SESSION_EXPIRED_EVENT: 'stockflow:session-expired',
}));

jest.mock('@/lib/api/inventoryApi', () => ({
  inventoryApi: {
    transfer: (...args: unknown[]) => mockTransfer(...args),
    listTransfers: jest.fn().mockResolvedValue([]),
  },
}));

import React from 'react';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import AdjustmentsPage from '@/app/(dashboard)/inventory/adjustments/page';
import TransfersPage from '@/app/(dashboard)/inventory/transfers/page';
import { isInboundMovement } from '@/app/(dashboard)/inventory/movements/page';
import { approvalEndpoint } from '@/lib/salesApprovals';

beforeEach(() => {
  mockMutate.mockReset();
  mockTransfer.mockReset();
  mockToast.mockReset();
  mockInvalidate.mockClear();
});

describe('Adjustments page', () => {
  it('submits the selected warehouse and a real reason', async () => {
    mockMutate.mockResolvedValue({ id: 7, status: 'APPROVED' });
    render(<AdjustmentsPage />);

    fireEvent.click(screen.getByRole('button', { name: /new adjustment/i }));

    fireEvent.change(screen.getByLabelText('Product'), { target: { value: '9' } });
    fireEvent.change(screen.getByLabelText('Warehouse'), { target: { value: '2' } });
    fireEvent.change(
      screen.getByLabelText(/Quantity \(positive = add/i),
      { target: { value: '-3' } },
    );
    fireEvent.change(screen.getByLabelText('Reason / Note'), {
      target: { value: 'Damaged goods' },
    });

    fireEvent.click(screen.getByRole('button', { name: /apply adjustment/i }));

    await waitFor(() =>
      expect(mockMutate).toHaveBeenCalledWith({
        productId: 9,
        warehouseId: 2,
        qty: -3,
        note: 'Damaged goods',
        reason: 'Damaged goods',
      }),
    );
    expect(mockToast).toHaveBeenCalledWith('success', 'Stock adjusted successfully');
  });

  it('does not claim stock changed when the backend returns PENDING', async () => {
    mockMutate.mockResolvedValue({ id: 8, status: 'PENDING' });
    render(<AdjustmentsPage />);

    fireEvent.click(screen.getByRole('button', { name: /new adjustment/i }));
    fireEvent.change(screen.getByLabelText('Product'), { target: { value: '9' } });
    fireEvent.change(screen.getByLabelText('Warehouse'), { target: { value: '2' } });
    fireEvent.change(
      screen.getByLabelText(/Quantity \(positive = add/i),
      { target: { value: '-1' } },
    );
    fireEvent.change(screen.getByLabelText('Reason / Note'), {
      target: { value: 'Needs review' },
    });
    fireEvent.click(screen.getByRole('button', { name: /apply adjustment/i }));

    await waitFor(() =>
      expect(mockToast).toHaveBeenCalledWith(
        'info',
        'Adjustment submitted for approval',
        expect.stringContaining('has not changed'),
      ),
    );
    expect(mockToast).not.toHaveBeenCalledWith('success', 'Stock adjusted successfully');
  });

  it('shows the backend 409 message and keeps the form open', async () => {
    mockMutate.mockRejectedValue({
      response: {
        data: {
          message: 'This business has 2 active warehouses. Choose the warehouse this transaction belongs to.',
        },
      },
    });
    render(<AdjustmentsPage />);

    fireEvent.click(screen.getByRole('button', { name: /new adjustment/i }));
    fireEvent.change(screen.getByLabelText('Product'), { target: { value: '9' } });
    // The form is valid; the backend can still refuse a warehouse for a
    // branch/permission reason. That business message must reach the user.
    fireEvent.change(screen.getByLabelText('Warehouse'), { target: { value: '2' } });
    fireEvent.change(
      screen.getByLabelText(/Quantity \(positive = add/i),
      { target: { value: '-1' } },
    );
    fireEvent.change(screen.getByLabelText('Reason / Note'), {
      target: { value: 'Warehouse not permitted' },
    });
    fireEvent.click(screen.getByRole('button', { name: /apply adjustment/i }));

    await waitFor(() =>
      expect(mockToast).toHaveBeenCalledWith(
        'error',
        'Adjustment failed',
        expect.stringContaining('2 active warehouses'),
      ),
    );
    expect(screen.getByRole('dialog')).toBeInTheDocument();
  });
});

describe('Transfers page', () => {
  it('calls the atomic /movements/transfer contract with source and destination', async () => {
    mockTransfer.mockResolvedValue([{ id: 1 }, { id: 2 }]);
    render(<TransfersPage />);

    fireEvent.click(screen.getByRole('button', { name: /new transfer/i }));
    fireEvent.change(screen.getByLabelText('From Warehouse'), { target: { value: '1' } });
    fireEvent.change(screen.getByLabelText('To Warehouse'), { target: { value: '2' } });
    fireEvent.change(screen.getByLabelText('Product'), { target: { value: '9' } });
    fireEvent.change(screen.getByLabelText('Quantity'), { target: { value: '3' } });
    fireEvent.click(screen.getByRole('button', { name: /create transfer/i }));

    await waitFor(() =>
      expect(mockTransfer).toHaveBeenCalledWith(
        expect.objectContaining({
          productId: 9,
          warehouseId: 1,
          destinationWarehouseId: 2,
          type: 'TRANSFER',
          quantity: 3,
          reason: expect.stringContaining('Main Warehouse'),
        }),
      ),
    );
    expect(mockToast).toHaveBeenCalledWith(
      'success',
      'Transfer completed',
      expect.stringContaining('2 ledger entries'),
    );
  });

  it('reports a rejected transfer as an error, never a success', async () => {
    mockTransfer.mockRejectedValue({
      response: { data: { message: 'Insufficient stock in warehouse' } },
    });
    render(<TransfersPage />);

    fireEvent.click(screen.getByRole('button', { name: /new transfer/i }));
    fireEvent.change(screen.getByLabelText('From Warehouse'), { target: { value: '1' } });
    fireEvent.change(screen.getByLabelText('To Warehouse'), { target: { value: '2' } });
    fireEvent.change(screen.getByLabelText('Product'), { target: { value: '9' } });
    fireEvent.change(screen.getByLabelText('Quantity'), { target: { value: '3' } });
    fireEvent.click(screen.getByRole('button', { name: /create transfer/i }));

    await waitFor(() =>
      expect(mockToast).toHaveBeenCalledWith(
        'error',
        'Transfer failed',
        expect.stringContaining('Insufficient stock'),
      ),
    );
    expect(mockToast).not.toHaveBeenCalledWith('success', expect.anything(), expect.anything());
  });
});

describe('movement direction display', () => {
  it('derives direction from the signed quantity when the alias is absent', () => {
    expect(isInboundMovement('', 5)).toBe(true);
    expect(isInboundMovement('', -5)).toBe(false);
  });

  it('accepts an uppercase direction from the backend DTO', () => {
    expect(isInboundMovement('IN', -1)).toBe(true);
    expect(isInboundMovement('OUT', 1)).toBe(false);
  });
});

describe('sale approval endpoint', () => {
  it('uses the controller spelling for all four decisions', () => {
    expect(approvalEndpoint(3, 'void', 'approve')).toBe('/sales/3/void-approve');
    expect(approvalEndpoint(3, 'void', 'reject')).toBe('/sales/3/void-reject');
    expect(approvalEndpoint(3, 'refund', 'approve')).toBe('/sales/3/refund-approve');
    expect(approvalEndpoint(3, 'refund', 'reject')).toBe('/sales/3/refund-reject');
  });
});
