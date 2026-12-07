/**
 * POS server-side warehouse-resolution tests
 *
 * Warehouse selection follows the authenticated cashier's branch on the
 * server. The browser must not choose or submit a warehouse ID:
 *
 *   1. No warehouse list is fetched and no picker is rendered.
 *   2. Checkout is available without browser-supplied warehouse data.
 *   3. The create-sale request omits warehouseId for every warehouse layout.
 *   4. The receipt displays the warehouse resolved and returned by the server.
 */
import {
  render,
  screen,
  waitFor,
  fireEvent,
} from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import PosPage from '@/app/(dashboard)/sales/pos/page';
import { salesApi } from '@/lib/api/salesApi';
import { warehousesApi } from '@/lib/api/warehousesApi';

// ── Navigation ──────────────────────────────────────────────────────────────
jest.mock('next/navigation', () => ({
  useRouter: () => ({ push: jest.fn() }),
  usePathname: () => '/sales/pos',
}));

// ── API mocks ────────────────────────────────────────────────────────────────
jest.mock('@/lib/api/salesApi');
jest.mock('@/lib/api/warehousesApi');
jest.mock('@/hooks/useChapa', () => ({
  useChapaEnabled: () => ({ data: false }),
}));
jest.mock('@/lib/api/customersApi', () => ({
  customersApi: { list: jest.fn().mockResolvedValue([]) },
}));

// ── Products hook ────────────────────────────────────────────────────────────
jest.mock('@/hooks/useProducts', () => ({
  useProducts: () => ({
    data: [
      {
        id: 5,
        sku: 'DEL-INSP-002',
        barcode: '8851234567890',
        name: 'Dell Inspiron',
        sellingPrice: 100,
        quantity: 12,
        active: true,
        categoryName: 'Laptops',
      },
    ],
    isLoading: false,
  }),
}));

// ── Toast ────────────────────────────────────────────────────────────────────
jest.mock('@/components/ui/ToastProvider', () => ({
  useToast: () => ({ toast: jest.fn() }),
}));

// ── Auth — mock useAuth so the component can mount without AuthProvider ───────
jest.mock('@/lib/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { id: 1, username: 'cashier1', fullName: 'Test Cashier', roles: ['CASHIER'] },
    hasPermission: (_perm: string) => true,
    isAuthenticated: true,
    isLoading: false,
    login: jest.fn(),
    logout: jest.fn(),
  }),
}));

// ── Typed mock refs ──────────────────────────────────────────────────────────
const mockedCreate = salesApi.create as jest.MockedFunction<typeof salesApi.create>;
const mockedWarehouses = warehousesApi.list as jest.MockedFunction<
  typeof warehousesApi.list
>;

// ── Render helper ────────────────────────────────────────────────────────────
function renderPos() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: 0 } },
  });
  return render(
    <QueryClientProvider client={client}>
      <PosPage />
    </QueryClientProvider>,
  );
}

/** Adds "Dell Inspiron" to the cart. */
async function addToCart() {
  const card = await screen.findByText('Dell Inspiron');
  card.click();
}

/**
 * Fills the cash-tendered field and clicks "Complete Sale".
 * Waits for the button to become enabled first.
 */
async function completeCheckout() {
  const tendered = screen.queryByPlaceholderText(/cash given/i);
  if (tendered) {
    const setter = Object.getOwnPropertyDescriptor(
      window.HTMLInputElement.prototype,
      'value',
    )?.set;
    setter?.call(tendered, '999999');
    tendered.dispatchEvent(new Event('input', { bubbles: true }));
  }
  await waitFor(() =>
    expect(
      screen.getByRole('button', { name: /complete sale/i }),
    ).toBeEnabled(),
  );
  screen
    .getByRole('button', { name: /complete sale/i })
    .dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true }));
}

/**
 * Selects a warehouse from the picker (multi-warehouse scenario),
 * then fills the cash field and clicks "Complete Sale".
 */
// ── Default mock response for a successful sale ──────────────────────────────
const MOCK_SALE_RESPONSE = {
  id: 99,
  orderNumber: 'SO-000099',
  createdAt: new Date().toISOString(),
  totalAmount: 100,
  finalAmount: 115,
  status: 'PAID',
  warehouseId: 7,
  warehouseName: 'Server-selected Warehouse',
  items: [],
};

// ═══════════════════════════════════════════════════════════════════════════
describe('POS — server-side warehouse resolution', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (salesApi.posContext as jest.Mock).mockResolvedValue({
      organization: { id: 'default', name: 'Default Organization' },
      branch: { id: 'default-main', name: 'Main Branch' },
      warehouse: { id: '7', name: 'Server-selected Warehouse' },
      cashier: { id: 1, name: 'Test Cashier', username: 'cashier1' },
      currency: 'ETB', taxRate: 0.15, taxEnabled: true,
      paymentMethods: ['CASH', 'BANK', 'CHAPA'],
      walkInCustomerName: 'Walk-in Customer',
    });
    mockedCreate.mockResolvedValue(MOCK_SALE_RESPONSE);
  });

  // ── No client-side warehouse choice ───────────────────────────────────
  it('does not fetch warehouse choices or show a picker for multiple sites', async () => {
    mockedWarehouses.mockResolvedValue([
      { id: 1, name: 'Main Warehouse', active: true },
      { id: 2, name: 'Branch Warehouse', active: true },
    ]);

    renderPos();

    expect(screen.queryByLabelText('Select Warehouse')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Select Customer')).not.toBeInTheDocument();
    expect(mockedWarehouses).not.toHaveBeenCalled();
  });

  // ── Checkout is not blocked on browser warehouse state ────────────────
  it('allows checkout without a client warehouse selection', async () => {
    mockedWarehouses.mockResolvedValue([
      { id: 1, name: 'Main Warehouse', active: true },
      { id: 2, name: 'Branch Warehouse', active: true },
    ]);

    renderPos();
    await addToCart();

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /complete sale/i })).toBeEnabled();
    });
  });

  it('searches and scans products by barcode', async () => {
    renderPos();

    const search = await screen.findByPlaceholderText(/search by product name, sku, or barcode/i);
    fireEvent.change(search, { target: { value: '8851234567890' } });
    expect(screen.getByRole('button', { name: 'Dell Inspiron' })).toBeInTheDocument();

    fireEvent.keyDown(search, { key: 'Enter', code: 'Enter' });
    expect(await screen.findByRole('button', { name: 'Remove item' })).toBeInTheDocument();
  });

  it('shows the server-configured VAT without allowing a cashier to override it', async () => {
    renderPos();

    expect(await screen.findByText('VAT (15%)')).toBeInTheDocument();
    expect(screen.queryByRole('checkbox', { name: /include vat/i })).not.toBeInTheDocument();
  });

  // ── Client cannot choose a warehouse ─────────────────────────────────
  it('omits warehouseId from the sale request', async () => {
    mockedWarehouses.mockResolvedValue([
      { id: 1, name: 'Main Warehouse', active: true },
      { id: 2, name: 'Branch Warehouse', active: true },
    ]);

    renderPos();
    await addToCart();
    await completeCheckout();

    await waitFor(() => expect(mockedCreate).toHaveBeenCalled());
    const payload = mockedCreate.mock.calls[0][0] as Record<string, unknown>;
    expect(payload).not.toHaveProperty('warehouseId');
    expect(payload).not.toHaveProperty('tax');
  });

  // ── Single warehouse layout follows the same server-side contract ─────
  it('does not show a picker for a single warehouse either', async () => {
    mockedWarehouses.mockResolvedValue([{ id: 7, name: 'Only Warehouse', active: true }]);

    renderPos();

    expect(screen.queryByLabelText('Select Warehouse')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Select Customer')).not.toBeInTheDocument();
    expect(mockedWarehouses).not.toHaveBeenCalled();
  });

  it('guides administrators to configure a missing branch default warehouse', async () => {
    (salesApi.posContext as jest.Mock).mockRejectedValue({
      response: {
        data: {
          code: 'NO_DEFAULT_SELLING_WAREHOUSE',
          message: "Branch 'Main Branch' has no configured default selling warehouse.",
        },
      },
    });

    renderPos();

    expect(await screen.findByText(/Branch 'Main Branch' has no configured default selling warehouse/))
      .toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Configure default warehouse' }))
      .toBeInTheDocument();
    expect(screen.queryByText(/An authorized administrator must assign your branch and configure its default selling warehouse before sales can be recorded/))
      .not.toBeInTheDocument();
  });

  // ── Display server's resolved warehouse in the receipt ─────────────────
  it('shows the backend-resolved warehouse in the saved sales order', async () => {
    mockedWarehouses.mockResolvedValue([{ id: 7, name: 'Only Warehouse', active: true }]);
    mockedCreate.mockResolvedValue({
      ...MOCK_SALE_RESPONSE,
      warehouseId: 7,
      warehouseName: 'Only Warehouse',
    } as Awaited<ReturnType<typeof salesApi.create>>);

    renderPos();
    await addToCart();
    await completeCheckout();

    await waitFor(() => expect(mockedCreate).toHaveBeenCalled());
    expect(await screen.findByRole('heading', { name: 'Saved Sales Order' })).toBeInTheDocument();
    expect(screen.getByText('Only Warehouse')).toBeInTheDocument();
  });

  // ── Inactive warehouse data is never exposed as a choice ───────────────
  it('does not expose active or inactive warehouse lists to the browser', async () => {
    mockedWarehouses.mockResolvedValue([
      { id: 1, name: 'Main Warehouse', active: true },
      { id: 3, name: 'Closed Annex', active: false },
      { id: 2, name: 'Branch Warehouse', active: true },
    ]);

    renderPos();

    expect(screen.queryByLabelText('Select Warehouse')).not.toBeInTheDocument();
    expect(screen.queryByText('Closed Annex')).not.toBeInTheDocument();
    expect(mockedWarehouses).not.toHaveBeenCalled();
  });

  // ── No warehouse ID, active or closed, can be sent by this UI ─────────
  it('never sends any warehouse ID to the API', async () => {
    mockedWarehouses.mockResolvedValue([
      { id: 1, name: 'Main Warehouse', active: true },
      { id: 3, name: 'Closed Annex', active: false },
    ]);

    renderPos();
    await addToCart();
    await completeCheckout();

    await waitFor(() => expect(mockedCreate).toHaveBeenCalled());
    const payload = mockedCreate.mock.calls[0][0] as Record<string, unknown>;
    expect(payload).not.toHaveProperty('warehouseId');
  });

  it('never shows "No products match your search or filter." while context is loading or unavailable', async () => {
    let resolveCtx!: (value: unknown) => void;
    (salesApi.posContext as jest.Mock).mockImplementation(
      () => new Promise((resolve) => { resolveCtx = resolve; }),
    );

    renderPos();

    expect(screen.getByText(/Resolving your selling branch and warehouse/i)).toBeInTheDocument();
    expect(screen.queryByText('No products match your search or filter.')).not.toBeInTheDocument();

    resolveCtx({
      organization: { id: 'default', name: 'Default Organization' },
      branch: { id: 'default-main', name: 'Main Branch' },
      warehouse: { id: '7', name: 'Server-selected Warehouse' },
      cashier: { id: 1, name: 'Test Cashier', username: 'cashier1' },
      currency: 'ETB', taxRate: 0.15, taxEnabled: true,
      paymentMethods: ['CASH', 'BANK'],
      walkInCustomerName: 'Walk-in Customer',
    });

    expect(await screen.findByText('Dell Inspiron')).toBeInTheDocument();
  });

  it('reloads POS context and invalidates product queries on Refresh context', async () => {
    const client = new QueryClient({
      defaultOptions: { queries: { retry: false, gcTime: 0 } },
    });
    const invalidateSpy = jest.spyOn(client, 'invalidateQueries');
    render(
      <QueryClientProvider client={client}>
        <PosPage />
      </QueryClientProvider>,
    );

    expect(await screen.findByText('Dell Inspiron')).toBeInTheDocument();
    const callsBefore = (salesApi.posContext as jest.Mock).mock.calls.length;

    fireEvent.click(screen.getByRole('button', { name: /refresh context/i }));

    await waitFor(() =>
      expect((salesApi.posContext as jest.Mock).mock.calls.length).toBeGreaterThan(callsBefore),
    );
    expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['products'] });
  });
});
