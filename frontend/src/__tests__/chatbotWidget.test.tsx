import React from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import ChatbotWidget from '@/components/chat/ChatbotWidget';
import { ToastProvider } from '@/components/ui/ToastProvider';
import { useAuth, Role } from '@/lib/auth/AuthProvider';
import {
  chatbotApi,
  customerChatbotApi,
  CUSTOMER_SESSION_KEY,
} from '@/lib/api/chatbotApi';

let currentPath = '/dashboard';

jest.mock('next/navigation', () => ({
  usePathname: () => currentPath,
}));

jest.mock('@/lib/auth/AuthProvider', () => ({
  useAuth: jest.fn(),
  LOGOUT_EVENT: 'stockflow:logout',
}));

jest.mock('@/lib/api/chatbotApi', () => {
  const actual = jest.requireActual('@/lib/api/chatbotApi');
  return {
    ...actual,
    chatbotApi: {
      capabilities: jest.fn(),
      ask: jest.fn(),
      conversations: jest.fn(),
      startConversation: jest.fn(),
      history: jest.fn(),
      deleteConversation: jest.fn(),
    },
    customerChatbotApi: {
      openSession: jest.fn(),
      ask: jest.fn(),
      conversations: jest.fn(),
      history: jest.fn(),
      deleteConversation: jest.fn(),
      closeSession: jest.fn(),
    },
  };
});

const mockedUseAuth = useAuth as jest.MockedFunction<typeof useAuth>;
const mockedStaffApi = chatbotApi as jest.Mocked<typeof chatbotApi>;
const mockedCustomerApi = customerChatbotApi as jest.Mocked<
  typeof customerChatbotApi
>;

function setSignedOut() {
  mockedUseAuth.mockReturnValue({
    user: null,
    isLoading: false,
    login: jest.fn(),
    logout: jest.fn(),
    hasPermission: () => false,
  });
}

function setStaffUser(role: Role, permissions: string[], id = 1) {
  mockedUseAuth.mockReturnValue({
    user: {
      id,
      username: role.toLowerCase(),
      email: `${role.toLowerCase()}@stockflow.local`,
      fullName: `Test ${role}`,
      role,
      permissions,
    },
    isLoading: false,
    login: jest.fn(),
    logout: jest.fn(),
    hasPermission: (permission: string) =>
      role === 'SUPER_ADMIN' || permissions.includes(permission),
  });
}

function renderWidget() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return render(
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <ChatbotWidget />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  jest.clearAllMocks();
  localStorage.clear();
  currentPath = '/dashboard';
  mockedStaffApi.conversations.mockResolvedValue([]);
  mockedCustomerApi.conversations.mockResolvedValue([]);
});

describe('ChatbotWidget', () => {
  it('renders the floating chat icon on any page and opens customer support when signed out', async () => {
    currentPath = '/login';
    setSignedOut();
    const user = userEvent.setup();
    renderWidget();

    const launcher = screen.getByTestId('chatbot-launcher');
    expect(launcher).toHaveAttribute('data-chatbot-role', 'CUSTOMER');
    expect(launcher).toHaveAttribute('data-chatbot-mode', 'customer');

    await user.click(launcher);

    expect(
      screen.getByRole('dialog', { name: 'StockFlow Support' }),
    ).toBeInTheDocument();
    expect(screen.getByLabelText('Email address')).toBeInTheDocument();
    expect(screen.getByLabelText('Order number')).toBeInTheDocument();
    expect(mockedStaffApi.conversations).not.toHaveBeenCalled();
  });

  it('opens an active customer chat directly when a customer session already exists', async () => {
    currentPath = '/products';
    setSignedOut();
    localStorage.setItem(
      CUSTOMER_SESSION_KEY,
      JSON.stringify({
        token: 'cust-tok-1',
        customerName: 'Abebe Kebede',
        email: 'abebe@example.com',
        expiresAt: new Date(Date.now() + 60_000).toISOString(),
        note: '',
      }),
    );
    mockedCustomerApi.ask.mockResolvedValueOnce({
      conversationId: 12,
      text: 'Your order SO-000123 is CONFIRMED.',
      deterministic: true,
      guardIntervened: false,
      note: null,
      toolResults: {},
    });

    const user = userEvent.setup();
    renderWidget();

    await user.click(screen.getByTestId('chatbot-launcher'));

    expect(screen.getByText('Abebe Kebede')).toBeInTheDocument();
    const chat = screen.getByLabelText('Customer assistant');
    expect(chat).toBeInTheDocument();

    await user.click(
      screen.getByRole('button', { name: 'Where is my order SO-000123?' }),
    );
    await waitFor(() =>
      expect(
        screen.getByText('Your order SO-000123 is CONFIRMED.'),
      ).toBeInTheDocument(),
    );
    expect(mockedCustomerApi.ask).toHaveBeenCalledWith(
      'cust-tok-1',
      'Where is my order SO-000123?',
      null,
    );
    expect(mockedStaffApi.ask).not.toHaveBeenCalled();
  });

  it('automatically opens the Manager AI Assistant with permitted suggestions', async () => {
    currentPath = '/sales';
    setStaffUser('MANAGER', [
      'AI_ASSISTANT_USE',
      'PROFIT_LOSS_READ',
      'INVENTORY_READ',
      'FINANCIAL_REPORT_VIEW',
    ]);
    mockedStaffApi.ask.mockResolvedValueOnce({
      conversationId: 5,
      text: 'Net profit this month was ETB 5,200.00.',
      deterministic: true,
      guardIntervened: false,
      note: null,
      toolResults: {},
    });

    const user = userEvent.setup();
    renderWidget();

    const launcher = screen.getByTestId('chatbot-launcher');
    expect(launcher).toHaveAttribute('data-chatbot-role', 'MANAGER');
    expect(launcher).toHaveAttribute('data-chatbot-mode', 'staff');

    await user.click(launcher);

    expect(
      screen.getByRole('dialog', { name: 'Manager AI Assistant' }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('button', { name: 'What was our net profit this month?' }),
    ).toBeInTheDocument();

    await user.click(
      screen.getByRole('button', { name: 'What was our net profit this month?' }),
    );
    await waitFor(() =>
      expect(
        screen.getByText('Net profit this month was ETB 5,200.00.'),
      ).toBeInTheDocument(),
    );
    expect(mockedStaffApi.ask).toHaveBeenCalledWith(
      'What was our net profit this month?',
      null,
      undefined,
    );
  });

  it('scopes Supervisor suggestions to operational topics and excludes profit prompts', async () => {
    setStaffUser('SUPERVISOR', [
      'AI_ASSISTANT_USE',
      'PRODUCT_READ',
      'INVENTORY_READ',
      'SALE_VOID_APPROVE',
    ]);
    const user = userEvent.setup();
    renderWidget();

    await user.click(screen.getByTestId('chatbot-launcher'));

    expect(
      screen.getByRole('dialog', { name: 'Supervisor AI Assistant' }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('button', {
        name: 'Which products are likely to run out in the next seven days?',
      }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole('button', {
        name: 'What was our net profit this month?',
      }),
    ).not.toBeInTheDocument();
  });

  it('scopes Accountant suggestions to financial topics and excludes stock ops prompts', async () => {
    currentPath = '/accountant';
    setStaffUser('ACCOUNTANT', [
      'AI_ASSISTANT_USE',
      'PROFIT_LOSS_READ',
      'FINANCIAL_REPORT_VIEW',
      'PAYABLE_READ',
      'RECEIVABLE_READ',
      'INVENTORY_VALUE_VIEW',
      'ACCOUNTING_VIEW',
    ]);
    const user = userEvent.setup();
    renderWidget();

    await user.click(screen.getByTestId('chatbot-launcher'));

    expect(
      screen.getByRole('dialog', { name: 'Accountant AI Assistant' }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('button', {
        name: 'What was our net profit this month?',
      }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole('button', {
        name: 'Which products are likely to run out in the next seven days?',
      }),
    ).not.toBeInTheDocument();
  });

  it('opens the role-restricted panel for Cashier without hitting staff chatbot endpoints', async () => {
    currentPath = '/sales/pos';
    setStaffUser('CASHIER', ['SALE_CREATE', 'SALE_READ', 'CUSTOMER_READ']);
    const user = userEvent.setup();
    renderWidget();

    const launcher = screen.getByTestId('chatbot-launcher');
    expect(launcher).toHaveAttribute('data-chatbot-role', 'CASHIER');
    expect(launcher).toHaveAttribute('data-chatbot-mode', 'restricted');

    await user.click(launcher);

    expect(
      screen.getByText(/Staff AI Assistant is not enabled for Cashier/i),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'New Sale / POS' })).toHaveAttribute(
      'href',
      '/sales/pos',
    );
    expect(mockedStaffApi.conversations).not.toHaveBeenCalled();

    // Can still switch into Customer Support Chat when assisting a shopper
    await user.click(
      screen.getByRole('button', { name: 'Open Customer Support Chat' }),
    );
    expect(screen.getByLabelText('Email address')).toBeInTheDocument();
  });

  it('opens the role-restricted panel for Inventory Staff with inventory shortcuts', async () => {
    currentPath = '/inventory';
    setStaffUser('INVENTORY_STAFF', [
      'INVENTORY_READ',
      'INVENTORY_ADJUST',
      'INVENTORY_TRANSFER',
    ]);
    const user = userEvent.setup();
    renderWidget();

    await user.click(screen.getByTestId('chatbot-launcher'));

    expect(
      screen.getByText(
        /Staff AI Assistant is not enabled for Inventory Staff/i,
      ),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Stock Overview' })).toHaveAttribute(
      'href',
      '/inventory',
    );
    expect(screen.getByRole('link', { name: 'Adjustments' })).toHaveAttribute(
      'href',
      '/inventory/adjustments',
    );
  });

  it('closes the chatbot dialog on Escape', async () => {
    setStaffUser('SUPER_ADMIN', []);
    const user = userEvent.setup();
    renderWidget();

    await user.click(screen.getByTestId('chatbot-launcher'));
    expect(
      screen.getByRole('dialog', { name: 'Admin AI Assistant' }),
    ).toBeInTheDocument();

    await user.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });
});
