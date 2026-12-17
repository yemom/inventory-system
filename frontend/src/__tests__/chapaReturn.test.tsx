/**
 * Chapa return page tests: never trust URL status; single verify; states.
 */
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import ChapaReturnPage from '@/app/(dashboard)/payments/chapa/return/page';
import { paymentsApi } from '@/lib/api/paymentsApi';

jest.mock('@/lib/api/paymentsApi', () => ({
  paymentsApi: { chapaVerify: jest.fn(), chapaStatus: jest.fn() },
}));

let searchParamsValue = new URLSearchParams();
jest.mock('next/navigation', () => ({
  useSearchParams: () => searchParamsValue,
}));

jest.mock('next/link', () => ({
  __esModule: true,
  default: ({ children, href }: { children: React.ReactNode; href: string }) => <a href={href}>{children}</a>,
}));

const mockedVerify = paymentsApi.chapaVerify as jest.Mock;

function setParams(qs: string) {
  searchParamsValue = new URLSearchParams(qs);
}

beforeEach(() => {
  jest.clearAllMocks();
  setParams('');
});

test('reads transaction reference safely and verifies', async () => {
  setParams('tx_ref=SF-abc123&status=success'); // status ignored
  mockedVerify.mockResolvedValue({ status: 'COMPLETED', verified: true, txRef: 'SF-abc123', amount: 100, currency: 'ETB' });
  render(<ChapaReturnPage />);
  await waitFor(() => expect(screen.getByText(/payment verified/i)).toBeInTheDocument());
  expect(mockedVerify).toHaveBeenCalledWith('SF-abc123');
  expect(mockedVerify).toHaveBeenCalledTimes(1); // not an uncontrolled loop
});

test('alternative trx_ref param name', async () => {
  setParams('trx_ref=SF-xyz');
  mockedVerify.mockResolvedValue({ status: 'COMPLETED', verified: true, txRef: 'SF-xyz' });
  render(<ChapaReturnPage />);
  await waitFor(() => expect(mockedVerify).toHaveBeenCalledWith('SF-xyz'));
});

test('malformed tx_ref is rejected safely', async () => {
  setParams('tx_ref=' + encodeURIComponent('SF-x; DROP TABLE payments;--'));
  render(<ChapaReturnPage />);
  await waitFor(() => expect(screen.getByText(/no transaction reference/i)).toBeInTheDocument());
  expect(mockedVerify).not.toHaveBeenCalled();
});

test('loading state shown', () => {
  setParams('tx_ref=SF-abc');
  mockedVerify.mockReturnValue(new Promise(() => {}));
  render(<ChapaReturnPage />);
  expect(screen.getByText(/verifying payment/i)).toBeInTheDocument();
});

test('verified success displayed', async () => {
  setParams('tx_ref=SF-abc');
  mockedVerify.mockResolvedValue({
    status: 'COMPLETED', verified: true, txRef: 'SF-abc', amount: 100, currency: 'ETB',
    salePaymentStatus: 'PAID', saleAmountPaid: 100, saleOutstanding: 0, saleOrderId: 5,
  });
  render(<ChapaReturnPage />);
  await waitFor(() => expect(screen.getByText(/payment verified/i)).toBeInTheDocument());
  expect(screen.getByText('Completed')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: /back to sale$/i })).toHaveAttribute('href', '/sales/5');
  expect(screen.getByRole('link', { name: /payment ledger/i })).toHaveAttribute('href', '/finance/payments');
});

test('failed status displayed', async () => {
  setParams('tx_ref=SF-abc');
  mockedVerify.mockResolvedValue({ status: 'FAILED', verified: false, txRef: 'SF-abc', message: 'declined' });
  render(<ChapaReturnPage />);
  await waitFor(() => expect(screen.getByText(/payment not completed/i)).toBeInTheDocument());
});

test('cancelled status displayed', async () => {
  setParams('tx_ref=SF-abc');
  mockedVerify.mockResolvedValue({ status: 'CANCELLED', verified: false, txRef: 'SF-abc' });
  render(<ChapaReturnPage />);
  await waitFor(() => expect(screen.getByText('Cancelled')).toBeInTheDocument());
});

test('pending status with retry guidance', async () => {
  setParams('tx_ref=SF-abc');
  mockedVerify.mockResolvedValue({ status: 'PENDING', verified: false, txRef: 'SF-abc' });
  render(<ChapaReturnPage />);
  await waitFor(() => expect(screen.getByText(/payment pending/i)).toBeInTheDocument());
  expect(screen.getByText(/no payment has been recorded/i)).toBeInTheDocument();
  // retry is explicit
  fireEvent.click(screen.getByRole('button', { name: /retry verification/i }));
  await waitFor(() => expect(mockedVerify).toHaveBeenCalledTimes(2));
});

test('does not trust URL status=success without backend verification', async () => {
  setParams('tx_ref=SF-abc&status=success&verified=true');
  mockedVerify.mockResolvedValue({ status: 'PENDING', verified: false, txRef: 'SF-abc' });
  render(<ChapaReturnPage />);
  // even though URL says success, backend says pending -> pending shown, not success
  await waitFor(() => expect(screen.getByText(/payment pending/i)).toBeInTheDocument());
  expect(screen.queryByText(/payment verified/i)).not.toBeInTheDocument();
});

test('verification unavailable (503) -> retry guidance, not success', async () => {
  setParams('tx_ref=SF-abc');
  mockedVerify.mockRejectedValue({ response: { status: 503, data: { message: 'unavailable' } } });
  render(<ChapaReturnPage />);
  await waitFor(() => expect(screen.getByText(/verification unavailable/i)).toBeInTheDocument());
  expect(screen.queryByText(/payment verified/i)).not.toBeInTheDocument();
});

test('unknown transaction (404) -> failed, no success', async () => {
  setParams('tx_ref=SF-nope');
  mockedVerify.mockRejectedValue({ response: { status: 404, data: { message: 'unknown' } } });
  render(<ChapaReturnPage />);
  await waitFor(() => expect(screen.getByText(/payment not completed/i)).toBeInTheDocument());
});

test('no reference -> guidance', async () => {
  setParams('');
  render(<ChapaReturnPage />);
  await waitFor(() => expect(screen.getByText(/no transaction reference/i)).toBeInTheDocument());
  expect(mockedVerify).not.toHaveBeenCalled();
  expect(screen.getByRole('link', { name: /back to pos/i })).toHaveAttribute('href', '/sales/pos');
});

test('reconciliation required after expiry -> warning displayed instead of normal fulfillment', async () => {
  setParams('tx_ref=SF-late');
  mockedVerify.mockResolvedValue({
    status: 'COMPLETED',
    verified: true,
    txRef: 'SF-late',
    amount: 345,
    currency: 'ETB',
    salePaymentStatus: 'UNPAID',
    reconciliationRequired: true,
    reconciliationNote: 'Payment verified after reservation expiration; stock unavailable.',
  });
  render(<ChapaReturnPage />);
  await waitFor(() => expect(
    screen.getByRole('heading', { name: /reconciliation required/i }),
  ).toBeInTheDocument());
  expect(screen.getByText(/stock unavailable/i)).toBeInTheDocument();
  expect(screen.getByRole('link', { name: /back to pos/i })).toHaveAttribute('href', '/sales/pos');
});

