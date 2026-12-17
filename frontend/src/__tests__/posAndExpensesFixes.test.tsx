import React from 'react';
import { render, screen, waitFor, act } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query';
import QueryProvider, { shouldRetryQueryFailure } from '@/providers/QueryProvider';
import { SESSION_EXPIRED_EVENT } from '@/lib/api/apiClient';
import ExpensesPage from '@/app/(dashboard)/finance/expenses/page';
import { expensesApi } from '@/lib/api/expensesApi';
import PosPage from '@/app/(dashboard)/sales/pos/page';
import { salesApi } from '@/lib/api/salesApi';
import { useProducts } from '@/hooks/useProducts';

const mockPush = jest.fn();
jest.mock('next/navigation', () => ({
  useRouter: () => ({ push: mockPush }),
  usePathname: () => '/sales/pos',
}));

jest.mock('@/components/ui/ToastProvider', () => ({
  useToast: () => ({ toast: jest.fn() }),
}));

jest.mock('@/lib/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { id: 1, username: 'admin', fullName: 'Admin User', role: 'SUPER_ADMIN', permissions: [] },
    hasPermission: () => true,
  }),
  LOGOUT_EVENT: 'stockflow:logout',
}));

jest.mock('@/lib/api/expensesApi', () => ({
  expensesApi: {
    list: jest.fn(),
    create: jest.fn(),
    delete: jest.fn(),
    approve: jest.fn(),
    reject: jest.fn(),
  },
}));

jest.mock('@/lib/api/salesApi');
jest.mock('@/lib/api/customersApi', () => ({ customersApi: { list: jest.fn().mockResolvedValue([]) } }));
jest.mock('@/hooks/useChapa', () => ({
  useChapaEnabled: () => ({ data: false }),
}));
jest.mock('@/hooks/useProducts', () => ({
  useProducts: jest.fn(),
}));

describe('Frontend audit remediations', () => {
  beforeEach(() => {
    jest.clearAllMocks();
  });

  describe('QueryProvider', () => {
    it('does not retry deterministic 4xx errors and retries transient 5xx up to 2 times', () => {
      expect(shouldRetryQueryFailure(0, { response: { status: 400 } })).toBe(false);
      expect(shouldRetryQueryFailure(0, { response: { status: 401 } })).toBe(false);
      expect(shouldRetryQueryFailure(0, { response: { status: 403 } })).toBe(false);
      expect(shouldRetryQueryFailure(0, { response: { status: 404 } })).toBe(false);
      expect(shouldRetryQueryFailure(0, { response: { status: 409 } })).toBe(false);
      expect(shouldRetryQueryFailure(0, { response: { status: 422 } })).toBe(false);

      expect(shouldRetryQueryFailure(0, { response: { status: 500 } })).toBe(true);
      expect(shouldRetryQueryFailure(1, { response: { status: 503 } })).toBe(true);
      expect(shouldRetryQueryFailure(2, { response: { status: 503 } })).toBe(false);
    });

    it('clears cached queries on logout and session-expired events', async () => {
      let fetchCount = 0;
      function Probe() {
        const { data } = useQuery({
          queryKey: ['probe'],
          queryFn: async () => {
            fetchCount += 1;
            return `val-${fetchCount}`;
          },
        });
        return <div data-testid="probe">{data ?? 'empty'}</div>;
      }

      function Harness() {
        const [show, setShow] = React.useState(true);
        return (
          <QueryProvider>
            <button type="button" onClick={() => setShow((v) => !v)}>toggle</button>
            {show ? <Probe /> : null}
          </QueryProvider>
        );
      }

      const user = userEvent.setup();
      render(<Harness />);

      await waitFor(() => expect(screen.getByTestId('probe')).toHaveTextContent('val-1'));

      act(() => {
        window.dispatchEvent(new CustomEvent('stockflow:logout'));
      });
      await user.click(screen.getByRole('button', { name: 'toggle' }));
      await user.click(screen.getByRole('button', { name: 'toggle' }));
      await waitFor(() => expect(screen.getByTestId('probe')).toHaveTextContent('val-2'));

      act(() => {
        window.dispatchEvent(new CustomEvent(SESSION_EXPIRED_EVENT));
      });
      await user.click(screen.getByRole('button', { name: 'toggle' }));
      await user.click(screen.getByRole('button', { name: 'toggle' }));
      await waitFor(() => expect(screen.getByTestId('probe')).toHaveTextContent('val-3'));
    });
  });

  describe('ExpensesPage approvals', () => {
    it('renders approve and reject buttons for pending expenses and invokes API mutations', async () => {
      const user = userEvent.setup();
      (expensesApi.list as jest.Mock).mockResolvedValue([
        {
          id: 42,
          transactionDate: '2026-12-01',
          category: 'Utilities',
          description: 'Electricity bill',
          createdBy: 'Accountant',
          status: 'PENDING',
          amount: 1500,
        },
      ]);
      (expensesApi.approve as jest.Mock).mockResolvedValue({ id: 42, status: 'APPROVED' });
      (expensesApi.reject as jest.Mock).mockResolvedValue({ id: 42, status: 'REJECTED' });

      const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
      render(
        <QueryClientProvider client={qc}>
          <ExpensesPage />
        </QueryClientProvider>,
      );

      const approveBtn = await screen.findByLabelText('Approve expense');
      const rejectBtn = await screen.findByLabelText('Reject expense');
      expect(approveBtn).toBeInTheDocument();
      expect(rejectBtn).toBeInTheDocument();

      await user.click(approveBtn);
      await waitFor(() => expect(expensesApi.approve).toHaveBeenCalledWith(42, undefined));

      await user.click(rejectBtn);
      await waitFor(() => expect(expensesApi.reject).toHaveBeenCalledWith(42, undefined));
    });
  });

  describe('PosPage warehouse scoping and order receipt navigation', () => {
    it('queries products scoped to resolved default warehouse and navigates via View Order button', async () => {
      const user = userEvent.setup();
      (salesApi.posContext as jest.Mock).mockResolvedValue({
        organization: { id: 'org-1', name: 'Org One' },
        branch: { id: 'br-9', name: 'Bole Branch', code: 'BL', active: true },
        warehouse: { id: 77, name: 'Bole Store', active: true, sellingEnabled: true },
        cashier: { id: 1, name: 'Cashier A' },
        currency: 'ETB',
        taxRate: 0.15,
        taxEnabled: true,
        maxDiscountPercent: 10,
        canSell: true,
      });
      (useProducts as jest.Mock).mockReturnValue({
        data: [
          {
            id: 5,
            sku: 'BAR-001',
            barcode: '89012345',
            name: 'Notebook A5',
            sellingPrice: 100,
            quantity: 10,
            active: true,
            categoryName: 'Stationery',
          },
        ],
        isLoading: false,
      });
      (salesApi.create as jest.Mock).mockResolvedValue({
        id: 101,
        reference: 'SO-000101',
        orderNumber: 'SO-000101',
        subtotal: 100,
        discount: 0,
        tax: 15,
        total: 115,
        paid: 115,
        cashier: { id: 1, name: 'Cashier A' },
        branch: { id: 'br-9', name: 'Bole Branch' },
        warehouseId: 77,
        warehouseName: 'Bole Store',
        items: [{ productId: 5, productName: 'Notebook A5', sku: 'BAR-001', quantity: 1, unitPrice: 100, total: 100 }],
      });

      const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
      render(
        <QueryClientProvider client={qc}>
          <PosPage />
        </QueryClientProvider>,
      );

      await waitFor(() => expect(useProducts).toHaveBeenLastCalledWith(77, true));

      await user.click(await screen.findByRole('button', { name: 'Notebook A5' }));
      await user.type(screen.getByPlaceholderText('Cash given (ETB)'), '120');
      await user.click(screen.getByRole('button', { name: /Complete Sale/ }));

      const viewOrderBtn = await screen.findByRole('button', { name: 'View Order' });
      await user.click(viewOrderBtn);
      expect(mockPush).toHaveBeenCalledWith('/sales/101');
    });
  });
});
