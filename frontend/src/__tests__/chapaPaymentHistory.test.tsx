/**
 * Payment history: CHAPA method, internal + external refs, status,
 * pending vs completed, finance totals exclude pending.
 */
import { render, screen, waitFor } from '@testing-library/react';
import PaymentsPage from '@/app/(dashboard)/finance/payments/page';
import { usePayments } from '@/hooks/useFinance';

jest.mock('@/hooks/useFinance');
jest.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ toast: jest.fn() }) }));

const mockedUsePayments = usePayments as jest.MockedFunction<typeof usePayments>;

function renderWith(rows: unknown[]) {
  mockedUsePayments.mockReturnValue({ data: rows, isLoading: false, error: null, refetch: jest.fn() } as any);
  return render(<PaymentsPage />);
}

const chapaCompleted = {
  id: 1, reference: 'PAY-aaaa', orderReference: 'SO-000001', type: 'IN', direction: 'IN',
  partyType: 'CUSTOMER', paymentMethod: 'CHAPA', status: 'COMPLETED', amount: 100,
  externalReference: 'SF-abc123', createdAt: '2026-11-28T10:00:00', transactionDate: '2026-11-28T10:00:00',
  orderReferenceAlias: null,
};

test('payment history displays CHAPA correctly with internal + external references + status', async () => {
  renderWith([chapaCompleted]);
  await waitFor(() => expect(screen.getByText('PAY-aaaa')).toBeInTheDocument());
  expect(screen.getByText(/CHAPA/i)).toBeInTheDocument();
  expect(screen.getByText(/ext: SF-abc123/i)).toBeInTheDocument();   // external reference
  expect(screen.getAllByText(/COMPLETED/i).length).toBeGreaterThan(0); // status
});

test('finance totals exclude pending Chapa transactions; pending shown separately', async () => {
  renderWith([
    chapaCompleted,
    { ...chapaCompleted, id: 2, reference: 'PAY-pending', status: 'PENDING', amount: 500, externalReference: 'SF-pending' },
  ]);
  await waitFor(() => expect(screen.getByText('PAY-aaaa')).toBeInTheDocument());
  // Total Received counts only completed (100), not pending (500)
  const received = screen.getByText(/total received/i).closest('div');
  expect(received?.textContent).toMatch(/100/);
  expect(received?.textContent).not.toMatch(/600/);
  // Pending Collection shows the 500 separately
  expect(screen.getByText(/pending collection/i).closest('div')?.textContent).toMatch(/500/);
});

test('transaction date shown', async () => {
  renderWith([chapaCompleted]);
  await waitFor(() => expect(screen.getByText('PAY-aaaa')).toBeInTheDocument());
  // date column rendered (formatted); not empty
  expect(screen.getAllByText(/2026/).length).toBeGreaterThan(0);
});
