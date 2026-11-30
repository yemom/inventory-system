/** Chapa gateway refund UI: approval-gated, initiation, verification. */
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import ChapaRefundButton from '@/components/payments/ChapaRefundButton';
import { paymentsApi } from '@/lib/api/paymentsApi';

jest.mock('@/lib/api/paymentsApi', () => ({
  paymentsApi: {
    chapaTransactionsForSale: jest.fn(),
    chapaRefund: jest.fn(),
    chapaRefundVerify: jest.fn(),
  },
}));

let mayCreate = true;
jest.mock('@/lib/auth/AuthProvider', () => ({
  useAuth: () => ({ hasPermission: (p: string) => p === 'PAYMENT_READ' || (mayCreate && p === 'PAYMENT_CREATE') }),
}));

const txs = [{ txRef: 'SF-1', amount: 100, currency: 'ETB', status: 'COMPLETED', paymentId: 5 }];

beforeEach(() => {
  jest.clearAllMocks();
  mayCreate = true;
  (paymentsApi.chapaTransactionsForSale as jest.Mock).mockResolvedValue(txs);
});

test('refund UI shown only for authorized users with a completed Chapa payment', async () => {
  render(<ChapaRefundButton saleOrderId={123} />);
  await waitFor(() => expect(screen.getByTestId('chapa-refund')).toBeInTheDocument());
});

test('refund UI hidden when no completed Chapa payment', async () => {
  (paymentsApi.chapaTransactionsForSale as jest.Mock).mockResolvedValue([]);
  const { container } = render(<ChapaRefundButton saleOrderId={123} />);
  await waitFor(() => expect(paymentsApi.chapaTransactionsForSale).toHaveBeenCalledWith(123));
  expect(container).toBeEmptyDOMElement();
});

test('refund UI hidden without PAYMENT_CREATE', async () => {
  mayCreate = false;
  const { container } = render(<ChapaRefundButton saleOrderId={123} />);
  await waitFor(() => expect(paymentsApi.chapaTransactionsForSale).toHaveBeenCalled());
  expect(container).toBeEmptyDOMElement();
});

test('initiation sends a fresh idempotency key and shows verification state', async () => {
  (paymentsApi.chapaRefund as jest.Mock).mockResolvedValue({
    id: 7, txRef: 'SF-1', status: 'INITIATED', amount: 50, chapaRefundId: 'RF-1',
  });
  render(<ChapaRefundButton saleOrderId={123} />);
  await waitFor(() => expect(screen.getByText(/initiate refund/i)).toBeInTheDocument());
  const input = screen.getByLabelText(/amount \(etb\)/i);
  fireEvent.change(input, { target: { value: '50' } });
  fireEvent.click(screen.getByText(/initiate refund/i));
  await waitFor(() => expect(paymentsApi.chapaRefund).toHaveBeenCalledTimes(1));
  const payload = (paymentsApi.chapaRefund as jest.Mock).mock.calls[0][0];
  expect(payload.txRef).toBe('SF-1');
  expect(payload.amount).toBe(50);
  expect(payload.idempotencyKey).toMatch(/^chapa-refund-/);
  await waitFor(() => expect(screen.getByText(/status: INITIATED/i)).toBeInTheDocument());
});

test('verification updates status from backend only', async () => {
  (paymentsApi.chapaRefund as jest.Mock).mockResolvedValue({
    id: 7, txRef: 'SF-1', status: 'INITIATED', chapaRefundId: 'RF-1',
  });
  (paymentsApi.chapaRefundVerify as jest.Mock).mockResolvedValue({
    id: 7, txRef: 'SF-1', status: 'COMPLETED', message: 'Refund confirmed and recorded',
  });
  render(<ChapaRefundButton saleOrderId={123} />);
  await waitFor(() => expect(screen.getByText(/initiate refund/i)).toBeInTheDocument());
  fireEvent.click(screen.getByText(/initiate refund/i));
  await waitFor(() => expect(screen.getByText(/verify refund/i)).toBeInTheDocument());
  fireEvent.click(screen.getByText(/verify refund/i));
  await waitFor(() => expect(screen.getByText(/status: COMPLETED/i)).toBeInTheDocument());
});
