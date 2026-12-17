/**
 * Chapa pay button + payment method availability tests.
 */
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import ChapaPayButton from '@/components/payments/ChapaPayButton';
import { paymentsApi } from '@/lib/api/paymentsApi';

jest.mock('@/lib/api/paymentsApi', () => ({
  paymentsApi: { chapaInitialize: jest.fn(), chapaStatus: jest.fn() },
}));

jest.mock('@/lib/auth/AuthProvider', () => ({
  useAuth: () => ({ hasPermission: (p: string) => p === 'PAYMENT_CREATE' }),
}));

// controllable Chapa-enabled flag
let chapaEnabledValue = true;
jest.mock('@/hooks/useChapa', () => ({
  useChapaEnabled: () => ({ data: chapaEnabledValue, isLoading: false }),
}));

const mockedChapaInitialize = paymentsApi.chapaInitialize as jest.Mock;

function renderButton(props: Partial<React.ComponentProps<typeof ChapaPayButton>> = {}) {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <ChapaPayButton saleOrderId={123} amount={100} {...props} />
    </QueryClientProvider>,
  );
}

// window.location.assign spy
const assignMock = jest.fn();
beforeAll(() => {
  Object.defineProperty(window, 'location', {
    configurable: true,
    value: { ...window.location, assign: assignMock },
  });
});

beforeEach(() => {
  jest.clearAllMocks();
  chapaEnabledValue = true;
});

test('Chapa payment option displayed when enabled', () => {
  renderButton();
  expect(screen.getByRole('button', { name: /pay with chapa/i })).toBeInTheDocument();
});

test('Chapa payment option unavailable when disabled', () => {
  chapaEnabledValue = false;
  const { container } = renderButton();
  expect(screen.queryByRole('button', { name: /pay with chapa/i })).not.toBeInTheDocument();
  expect(container).toBeEmptyDOMElement();
});

test('valid initialization redirects to real Chapa checkout_url', async () => {
  mockedChapaInitialize.mockResolvedValue({
    txRef: 'SF-abc', checkoutUrl: 'https://checkout.chapa.co/checkout/payment/x',
    status: 'PENDING', amount: '100.00', currency: 'ETB',
  });
  renderButton();
  fireEvent.click(screen.getByRole('button', { name: /pay with chapa/i }));
  await waitFor(() => expect(assignMock).toHaveBeenCalledWith('https://checkout.chapa.co/checkout/payment/x'));
  expect(mockedChapaInitialize).toHaveBeenCalledTimes(1);
  // called with server-validated params; amount rounded to 2dp; currency ETB
  expect(mockedChapaInitialize.mock.calls[0][0]).toMatchObject({ saleOrderId: 123, amount: 100, currency: 'ETB' });
});

test('does not redirect to unsafe checkout URL', async () => {
  mockedChapaInitialize.mockResolvedValue({ checkoutUrl: 'http://evil.example/x', status: 'PENDING' });
  renderButton();
  fireEvent.click(screen.getByRole('button', { name: /pay with chapa/i }));
  await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument());
  expect(assignMock).not.toHaveBeenCalled();
});

test('initialization failure displays an error', async () => {
  mockedChapaInitialize.mockRejectedValue({ response: { data: { message: 'Chapa down' } } });
  renderButton();
  fireEvent.click(screen.getByRole('button', { name: /pay with chapa/i }));
  await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent(/Chapa down/i));
  expect(assignMock).not.toHaveBeenCalled();
});

test('nothing is marked completed on initialization', async () => {
  mockedChapaInitialize.mockResolvedValue({
    txRef: 'SF-abc', checkoutUrl: 'https://checkout.chapa.co/checkout/payment/x', status: 'PENDING',
  });
  renderButton();
  fireEvent.click(screen.getByRole('button', { name: /pay with chapa/i }));
  await waitFor(() => expect(assignMock).toHaveBeenCalled());
  expect(mockedChapaInitialize.mock.calls[0][0].status).toBeUndefined();
});

test('duplicate clicks do not initialize multiple payments', async () => {
  let resolveInit!: (v: unknown) => void;
  mockedChapaInitialize.mockReturnValue(new Promise((res) => { resolveInit = res; }));
  renderButton();
  const button = screen.getByRole('button', { name: /pay with chapa/i });
  fireEvent.click(button);
  fireEvent.click(button);
  fireEvent.click(button);
  resolveInit({ checkoutUrl: 'https://checkout.chapa.co/checkout/payment/x', status: 'PENDING' });
  await waitFor(() => expect(assignMock).toHaveBeenCalled());
  expect(mockedChapaInitialize).toHaveBeenCalledTimes(1);
});

test('amount cannot exceed outstanding', async () => {
  renderButton({ amount: 100 });
  const input = screen.getByLabelText(/chapa payment amount/i);
  fireEvent.change(input, { target: { value: '150' } });
  fireEvent.click(screen.getByRole('button', { name: /pay with chapa/i }));
  await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument());
  expect(mockedChapaInitialize).not.toHaveBeenCalled();
});

test('passes entered customer phone number to Chapa initialization', async () => {
  mockedChapaInitialize.mockResolvedValue({
    txRef: 'SF-phone', checkoutUrl: 'https://checkout.chapa.co/checkout/payment/p', status: 'PENDING',
  });
  renderButton({ amount: 100 });
  fireEvent.change(screen.getByLabelText(/chapa customer phone/i), { target: { value: '+251 934 046 279' } });
  fireEvent.click(screen.getByRole('button', { name: /pay with chapa/i }));
  await waitFor(() => expect(assignMock).toHaveBeenCalledWith('https://checkout.chapa.co/checkout/payment/p'));
  expect(mockedChapaInitialize).toHaveBeenCalledWith(expect.objectContaining({
    saleOrderId: 123,
    amount: 100,
    phoneNumber: '0934046279',
  }));
});

test('partial payment amount is allowed', async () => {
  mockedChapaInitialize.mockResolvedValue({
    checkoutUrl: 'https://checkout.chapa.co/checkout/payment/x', status: 'PENDING',
  });
  renderButton({ amount: 100 });
  fireEvent.change(screen.getByLabelText(/chapa payment amount/i), { target: { value: '40' } });
  fireEvent.click(screen.getByRole('button', { name: /pay with chapa/i }));
  await waitFor(() => expect(mockedChapaInitialize).toHaveBeenCalledTimes(1));
  expect(mockedChapaInitialize.mock.calls[0][0].amount).toBe(40);
});
