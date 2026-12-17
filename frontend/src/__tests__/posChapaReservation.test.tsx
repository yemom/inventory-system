/**
 * POS Chapa temporary stock reservation UI tests:
 * - Selecting Chapa creates pending sale + initializes checkout + redirects
 * - Double clicks prevent duplicate submission
 * - Refreshing with pending Chapa checkout in sessionStorage displays pending state without duplicate sale
 * - Retrying after initialization error reuses the existing saleOrderId
 * - Cancelling pending checkout calls chapaCancel and releases banner
 */
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import PosPage from '@/app/(dashboard)/sales/pos/page';
import { salesApi } from '@/lib/api/salesApi';
import { warehousesApi } from '@/lib/api/warehousesApi';
import { paymentsApi } from '@/lib/api/paymentsApi';

jest.mock('next/navigation', () => ({ useRouter: () => ({ push: jest.fn() }), usePathname: () => '/sales/pos' }));
jest.mock('@/lib/api/salesApi');
jest.mock('@/lib/api/warehousesApi');
jest.mock('@/lib/api/paymentsApi', () => ({
  paymentsApi: {
    chapaInitialize: jest.fn(),
    chapaStatus: jest.fn(),
    chapaTransaction: jest.fn(),
    chapaVerify: jest.fn(),
    chapaCancel: jest.fn(),
  },
}));
jest.mock('@/lib/api/customersApi', () => ({ customersApi: { list: jest.fn().mockResolvedValue([
  { id: 9, name: 'Cumar Aalmwin', phone: '+251 934 046 279', email: 'cumar@example.com' },
]) } }));
jest.mock('@/hooks/useProducts', () => ({
  useProducts: () => ({
    data: [
      {
        id: 5,
        sku: 'SKU-5',
        name: 'Item A',
        unit: 'pcs',
        sellingPrice: 100,
        quantity: 7,
        physicalQuantity: 10,
        reservedQuantity: 3,
        availableQuantity: 7,
        active: true,
      },
    ],
    isLoading: false,
  }),
}));
jest.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ toast: jest.fn() }) }));
jest.mock('@/lib/auth/AuthProvider', () => ({
  useAuth: () => ({ user: { id: 1, username: 'cashier1' }, hasPermission: () => true }),
}));
jest.mock('@/hooks/useChapa', () => ({ useChapaEnabled: () => ({ data: true, isLoading: false }) }));

const mockedCreate = salesApi.create as jest.MockedFunction<typeof salesApi.create>;
const mockedInit = paymentsApi.chapaInitialize as jest.Mock;
const mockedTx = paymentsApi.chapaTransaction as jest.Mock;
const mockedCancel = paymentsApi.chapaCancel as jest.Mock;

const assignMock = jest.fn();
beforeAll(() => {
  Object.defineProperty(window, 'location', { configurable: true, value: { ...window.location, assign: assignMock } });
});

function renderPos() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
  return render(
    <QueryClientProvider client={client}>
      <PosPage />
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  jest.clearAllMocks();
  window.sessionStorage.clear();
  (salesApi.posContext as jest.Mock).mockResolvedValue({
    organization: { id: 'default', name: 'Default Org' },
    branch: { id: 'default-main', name: 'Main Branch' },
    warehouse: { id: '1', name: 'Main Warehouse' },
    cashier: { id: 1, name: 'Cashier', username: 'cashier1' },
    currency: 'ETB',
    taxRate: 0.15,
    taxEnabled: true,
    paymentMethods: ['CASH', 'BANK', 'CHAPA'],
    walkInCustomerName: 'Walk-in Customer',
  });
  (warehousesApi.list as jest.Mock).mockResolvedValue([{ id: 1, name: 'Main Warehouse', active: true }]);
});

test('displays reserved stock count and initializes Chapa checkout once on double click', async () => {
  mockedCreate.mockResolvedValue({ id: 77, orderNumber: 'SO-000077', finalAmount: 115, items: [] } as any);
  mockedInit.mockResolvedValue({
    txRef: 'SF-tx1',
    checkoutUrl: 'https://checkout.chapa.co/checkout/payment/abc',
    saleOrderId: '77',
    status: 'PENDING',
    amount: '115.00',
    currency: 'ETB',
    reservationExpiresAt: new Date(Date.now() + 900_000).toISOString(),
  });

  renderPos();

  await waitFor(() => expect(screen.getByText(/3 reserved/i)).toBeInTheDocument());
  fireEvent.click(screen.getByRole('button', { name: /Item A/i }));
  fireEvent.click(screen.getByRole('button', { name: 'Chapa' }));
  fireEvent.change(screen.getByPlaceholderText(/Customer phone/i), {
    target: { value: '0912345678' },
  });
  fireEvent.change(screen.getByPlaceholderText(/Customer email \(optional\)/i), {
    target: { value: 'buyer@example.com' },
  });

  const submitBtn = screen.getByRole('button', { name: /Complete Sale/i });
  fireEvent.click(submitBtn);
  fireEvent.click(submitBtn);

  await waitFor(() => expect(assignMock).toHaveBeenCalledWith('https://checkout.chapa.co/checkout/payment/abc'));
  expect(mockedCreate).toHaveBeenCalledTimes(1);
  expect(mockedInit).toHaveBeenCalledTimes(1);
  // Receipt modal must NOT appear for pending Chapa checkout
  expect(screen.queryByRole('heading', { name: /Saved Sales Order/i })).not.toBeInTheDocument();
});

test('refreshing POS restores pending Chapa banner without creating a duplicate sale', async () => {
  window.sessionStorage.setItem(
    'stockflow_pos_pending_chapa',
    JSON.stringify({
      saleOrderId: 88,
      orderNumber: 'SO-000088',
      txRef: 'SF-pending88',
      checkoutUrl: 'https://checkout.chapa.co/checkout/payment/xyz',
      amount: 345,
      currency: 'ETB',
      status: 'PENDING',
    }),
  );
  mockedTx.mockResolvedValue({
    txRef: 'SF-pending88',
    status: 'PENDING',
    saleOrderId: 88,
    reservationExpiresAt: new Date(Date.now() + 600_000).toISOString(),
  });
  mockedCancel.mockResolvedValue({
    txRef: 'SF-pending88',
    status: 'CANCELLED',
    verified: false,
    message: 'Cancelled',
  });

  renderPos();

  await waitFor(() => expect(screen.getByTestId('pending-chapa-banner')).toBeInTheDocument());
  expect(screen.getByText(/SO-000088/)).toBeInTheDocument();
  expect(screen.getByText(/Stock is temporarily reserved/i)).toBeInTheDocument();
  expect(mockedCreate).not.toHaveBeenCalled();

  fireEvent.click(screen.getByRole('button', { name: /Cancel/i }));
  await waitFor(() => expect(mockedCancel).toHaveBeenCalledWith('SF-pending88'));
  await waitFor(() => expect(screen.queryByTestId('pending-chapa-banner')).not.toBeInTheDocument());
});

test('retry after Chapa initialization failure reuses the existing saleOrderId', async () => {
  mockedCreate.mockResolvedValue({ id: 99, orderNumber: 'SO-000099', finalAmount: 115, items: [] } as any);
  mockedInit
    .mockRejectedValueOnce(new Error('Temporary Chapa error'))
    .mockResolvedValueOnce({
      txRef: 'SF-retry99',
      checkoutUrl: 'https://checkout.chapa.co/checkout/payment/retry',
      saleOrderId: '99',
      status: 'PENDING',
      amount: '115.00',
      currency: 'ETB',
    });

  renderPos();
  await waitFor(() => expect(screen.getByRole('button', { name: /Item A/i })).toBeInTheDocument());
  fireEvent.click(screen.getByRole('button', { name: /Item A/i }));
  fireEvent.click(screen.getByRole('button', { name: 'Chapa' }));
  fireEvent.change(screen.getByPlaceholderText(/Customer phone/i), {
    target: { value: '0912345678' },
  });
  fireEvent.change(screen.getByPlaceholderText(/Customer email \(optional\)/i), {
    target: { value: 'buyer@example.com' },
  });

  fireEvent.click(screen.getByRole('button', { name: /Complete Sale/i }));
  await waitFor(() => expect(mockedInit).toHaveBeenCalledTimes(1));

  fireEvent.click(screen.getByRole('button', { name: /Complete Sale/i }));
  await waitFor(() => expect(mockedInit).toHaveBeenCalledTimes(2));
  expect(mockedCreate).toHaveBeenCalledTimes(1);
  expect(assignMock).toHaveBeenCalledWith('https://checkout.chapa.co/checkout/payment/retry');
});

test('selecting a saved customer prefills contact information and sends normalized phone to Chapa', async () => {
  mockedCreate.mockResolvedValue({ id: 109, orderNumber: 'SO-000109', finalAmount: 115, items: [] } as any);
  mockedInit.mockResolvedValue({
    txRef: 'SF-cumar-1',
    checkoutUrl: 'https://checkout.chapa.co/checkout/payment/cumar',
    saleOrderId: '109',
    status: 'PENDING',
    amount: '115.00',
    currency: 'ETB',
  });

  renderPos();
  fireEvent.change(await screen.findByRole('combobox', { name: 'Sale customer' }), { target: { value: '9' } });
  fireEvent.click(screen.getByRole('button', { name: /Item A/i }));
  fireEvent.click(screen.getByRole('button', { name: 'Chapa' }));

  expect(screen.getByLabelText('Chapa customer phone')).toHaveValue('+251 934 046 279');
  expect(screen.getByLabelText('Chapa customer email')).toHaveValue('cumar@example.com');
  fireEvent.click(screen.getByRole('button', { name: /Complete Sale/i }));

  await waitFor(() => expect(mockedInit).toHaveBeenCalledTimes(1));
  expect(mockedCreate).toHaveBeenCalledWith(expect.objectContaining({ customerId: 9 }));
  expect(mockedInit).toHaveBeenCalledWith(expect.objectContaining({
    saleOrderId: 109,
    customerEmail: 'cumar@example.com',
    firstName: 'Cumar',
    lastName: 'Aalmwin',
    phoneNumber: '0934046279',
  }));
});

test('ambiguous initialize result preserves reference and does not start a second attempt', async () => {
  mockedCreate.mockResolvedValue({ id: 110, orderNumber: 'SO-000110', finalAmount: 115, items: [] } as any);
  mockedInit.mockRejectedValue({ response: { status: 503, data: {
    code: 'CHAPA_RECONCILIATION_REQUIRED',
    message: 'Do not start another payment',
    requestId: 'req-chapa-1',
    transactionReference: 'SF-ambiguous-110',
  } } });

  renderPos();
  fireEvent.click(await screen.findByRole('button', { name: /Item A/i }));
  fireEvent.click(screen.getByRole('button', { name: 'Chapa' }));
  fireEvent.change(screen.getByLabelText('Chapa customer phone'), { target: { value: '0912345678' } });
  fireEvent.click(screen.getByRole('button', { name: /Complete Sale/i }));

  await waitFor(() => expect(screen.getByTestId('pending-chapa-banner')).toHaveTextContent('SF-ambiguous-110'));
  expect(mockedCreate).toHaveBeenCalledTimes(1);
  expect(mockedInit).toHaveBeenCalledTimes(1);
  expect(window.sessionStorage.getItem('stockflow_pos_pending_chapa')).toContain('SF-ambiguous-110');
});

test('phone-only Chapa checkout initializes cleanly without requiring email', async () => {
  mockedCreate.mockResolvedValue({ id: 111, orderNumber: 'SO-000111', finalAmount: 115, items: [] } as any);
  mockedInit.mockResolvedValue({
    txRef: 'SF-phone-111',
    checkoutUrl: 'https://checkout.chapa.co/checkout/payment/phone111',
    saleOrderId: '111',
    status: 'PENDING',
    amount: '115.00',
    currency: 'ETB',
  });

  renderPos();
  fireEvent.click(await screen.findByRole('button', { name: /Item A/i }));
  fireEvent.click(screen.getByRole('button', { name: 'Chapa' }));
  fireEvent.change(screen.getByLabelText('Chapa customer phone'), { target: { value: '0934046279' } });
  fireEvent.click(screen.getByRole('button', { name: /Complete Sale/i }));

  await waitFor(() => expect(assignMock).toHaveBeenCalledWith('https://checkout.chapa.co/checkout/payment/phone111'));
  expect(mockedInit).toHaveBeenCalledWith(expect.objectContaining({
    saleOrderId: 111,
    phoneNumber: '0934046279',
    customerEmail: undefined,
  }));
});
