import apiClient from './apiClient';

export interface BankAccountRow {
  id: number;
  accountName: string;
  accountNumber: string;
  bankName: string;
  accountType: string;
  currency: string;
  currentBalance: number;
  glAccountCode?: string;
  branchId?: string;
  active: boolean;
}

export interface BankTransactionRow {
  id: number;
  bankAccountId: number;
  transactionDate: string;
  transactionType: string;
  amount: number;
  reference?: string;
  description?: string;
  reconciled: boolean;
  journalEntryId?: number;
}

export interface BankReconciliationRow {
  id: number;
  bankAccountId: number;
  bankAccountName?: string;
  statementDate: string;
  statementEndingBalance: number;
  bookBalance: number;
  difference: number;
  status: string;
  reconciledAt?: string;
  notes?: string;
}

export const bankingApi = {
  listAccounts: async (): Promise<BankAccountRow[]> => {
    const res = await apiClient.get('/banking/accounts');
    return res.data?.data ?? res.data ?? [];
  },
  createAccount: async (body: {
    accountName: string;
    accountNumber: string;
    bankName: string;
    accountType: string;
    glAccountCode?: string;
    openingBalance?: number;
  }): Promise<BankAccountRow> => {
    const res = await apiClient.post('/banking/accounts', body);
    return res.data?.data ?? res.data;
  },
  listTransactions: async (accountId: number): Promise<BankTransactionRow[]> => {
    const res = await apiClient.get(`/banking/accounts/${accountId}/transactions`);
    return res.data?.data ?? res.data ?? [];
  },
  recordTransaction: async (accountId: number, body: {
    transactionDate?: string;
    transactionType: 'RECEIPT' | 'DISBURSEMENT' | 'TRANSFER';
    amount: number;
    offsetAccountCode?: string;
    counterpartyAccountId?: number;
    reference?: string;
    description?: string;
  }): Promise<BankTransactionRow> => {
    const res = await apiClient.post(`/banking/accounts/${accountId}/transactions`, body);
    return res.data?.data ?? res.data;
  },
  listReconciliations: async (bankAccountId?: number): Promise<BankReconciliationRow[]> => {
    const res = await apiClient.get('/banking/reconciliations', {
      params: bankAccountId ? { bankAccountId } : {},
    });
    return res.data?.data ?? res.data ?? [];
  },
  reconcile: async (accountId: number, body: {
    statementDate: string;
    statementEndingBalance: number;
    clearedTransactionIds: number[];
    notes?: string;
  }): Promise<BankReconciliationRow> => {
    const res = await apiClient.post(`/banking/accounts/${accountId}/reconcile`, body);
    return res.data?.data ?? res.data;
  },
};
