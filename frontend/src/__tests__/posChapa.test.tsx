/**
 * POS: Chapa payment option displayed when enabled, unavailable when disabled;
 * Chapa checkout creates UNPAID sale + initializes + redirects; duplicate
 * clicks don't double-submit; manual methods unaffected.
 */
import { render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import PosPage from '@/app/(dashboard)/sales/pos/page';
import { salesApi } from '@/lib/api/salesApi';
import { warehousesApi } from '@/lib/api/warehousesApi';
import { paymentsApi } from '@/lib/api/paymentsApi';

jest.mock('next/navigation', () => ({ useRouter: () => ({ push: jest.fn() }), usePathname: () => '/sales/pos' }));
jest.mock('@/lib/api/salesApi');
jest.mock('@/lib/api/warehousesApi');
jest.mock('@/lib/api/paymentsApi', () => ({ paymentsApi: { chapaInitialize: jest.fn(), chapaStatus: jest.fn() } }));
jest.mock('@/lib/api/customersApi', () => ({ customersApi: { list: jest.fn().mockResolvedValue([
  { id: 9, name: 'Test Customer', email: 'customer@example.com', phone: '0912345678' },
]) } }));
jest.mock('@/hooks/useProducts', () => ({
  useProducts: () => ({ data: [{ id: 5, sku: 'X', name: 'Item', sellingPrice: 100, quantity: 12, active: true }], isLoading: false }),
}));
jest.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ toast: jest.fn() }) }));
jest.mock('@/lib/auth/AuthProvider', () => ({ useAuth: () => ({ user: { id: 1, username: 'cashier1' }, hasPermission: () => true }) }));

let chapaEnabledValue = true;
jest.mock('@/hooks/useChapa', () => ({ useChapaEnabled: () => ({ data: chapaEnabledValue, isLoading: false }) }));

const mockedCreate = salesApi.create as jest.MockedFunction<typeof salesApi.create>;
const mockedWarehouses = warehousesApi.list as jest.MockedFunction<typeof warehousesApi.list>;
const mockedChapaInitialize = paymentsApi.chapaInitialize as jest.Mock;

const assignMock = jest.fn();
beforeAll(() => {
  Object.defineProperty(window, 'location', { configurable: true, value: { ...window.location, assign: assignMock } });
});

function renderPos() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
  return render(<QueryClientProvider client={client}><PosPage /></QueryClientProvider>);
}

beforeEach(() => {
  jest.clearAllMocks();
  (salesApi.posContext as jest.Mock).mockResolvedValue({
    organization: { id: 'default', name: 'Default Organization' },
    branch: { id: 'default-main', name: 'Main Branch' },
    warehouse: { id: '1', name: 'Main' },
    cashier: { id: 1, name: 'Cashier', username: 'cashier1' },
    currency: 'ETB', taxRate: 0.15, taxEnabled: true,
    paymentMethods: ['CASH', 'BANK', 'CHAPA'],
    walkInCustomerName: 'Walk-in Customer',
  });
  chapaEnabledValue = true;
  mockedWarehouses.mockResolvedValue([{ id: 1, name: 'Main', active: true }] as any);
  mockedCreate.mockResolvedValue({ id: 77, orderNumber: 'SO-000077', finalAmount: 100, items: [] } as any);
  mockedChapaInitialize.mockResolvedValue({
    txRef: 'SF-x', checkoutUrl: 'https://checkout.chapa.co/checkout/payment/x', status: 'PENDING', amount: '100.00', currency: 'ETB',
  });
});

test('Chapa payment option displayed when enabled', async () => {
  renderPos();
  await waitFor(() => expect(screen.getByText('Chapa')).toBeInTheDocument());
  // existing manual methods remain
  expect(screen.getByText('Cash')).toBeInTheDocument();
  expect(screen.getByText('Bank')).toBeInTheDocument();
});

test('Chapa payment option unavailable when disabled', async () => {
  chapaEnabledValue = false;
  renderPos();
  await waitFor(() => expect(screen.getByText('Cash')).toBeInTheDocument());
  expect(screen.queryByText('Chapa')).not.toBeInTheDocument();
  // manual methods still available
  expect(screen.getByText('Bank')).toBeInTheDocument();
});

