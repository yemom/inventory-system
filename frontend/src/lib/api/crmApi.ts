import apiClient from './apiClient';

export interface CrmLead {
  id: number;
  leadNumber: string;
  contactName: string;
  companyName?: string;
  email?: string;
  phone?: string;
  source?: string;
  status: string;
  expectedValue: number;
  customerId?: number;
  customerName?: string;
  notes?: string;
}

export interface CrmOpportunity {
  id: number;
  opportunityNumber: string;
  title: string;
  leadId?: number;
  customerId?: number;
  customerName?: string;
  ownerName?: string;
  stage: string;
  amount: number;
  probability: number;
  commissionRate: number;
  expectedCloseDate?: string;
}

export interface CrmQuotation {
  id: number;
  quoteNumber: string;
  opportunityId: number;
  opportunityTitle: string;
  customerName: string;
  status: string;
  validUntil?: string;
  subtotal: number;
  discount: number;
  tax: number;
  total: number;
  saleOrderNumber?: string;
  items: Array<{
    id: number;
    productId: number;
    productName: string;
    sku: string;
    quantity: number;
    unitPrice: number;
    lineTotal: number;
  }>;
}

export interface CrmCommission {
  id: number;
  opportunityTitle: string;
  saleOrderNumber: string;
  ownerName: string;
  rate: number;
  saleAmount: number;
  commissionAmount: number;
  status: string;
  payoutReference?: string;
  paidAt?: string;
}

const data = <T>(response: { data: { data: T } }) => response.data.data;

export const crmApi = {
  leads: async () => data<CrmLead[]>(await apiClient.get('/crm/leads')),
  createLead: async (request: {
    contactName: string;
    companyName?: string;
    email?: string;
    phone?: string;
    source?: string;
    expectedValue?: number;
    notes?: string;
  }) => data<CrmLead>(await apiClient.post('/crm/leads', request)),
  convertLead: async (id: number, request: {
    title?: string;
    amount?: number;
    commissionRate?: number;
    expectedCloseDate?: string;
  }) => data<CrmOpportunity>(await apiClient.post(`/crm/leads/${id}/convert`, request)),
  opportunities: async () => data<CrmOpportunity[]>(await apiClient.get('/crm/opportunities')),
  quotations: async () => data<CrmQuotation[]>(await apiClient.get('/crm/quotations')),
  createQuotation: async (request: {
    opportunityId: number;
    validUntil?: string;
    discount?: number;
    items: Array<{ productId: number; quantity: number; unitPrice: number }>;
  }) => data<CrmQuotation>(await apiClient.post('/crm/quotations', request)),
  updateQuotationStatus: async (id: number, status: 'SENT' | 'ACCEPTED' | 'REJECTED') =>
    data<CrmQuotation>(await apiClient.patch(`/crm/quotations/${id}/status`, { status })),
  convertQuotation: async (id: number) =>
    data<CrmQuotation>(await apiClient.post(`/crm/quotations/${id}/convert`)),
  commissions: async () => data<CrmCommission[]>(await apiClient.get('/crm/commissions')),
  recordPayout: async (id: number, payoutReference: string) =>
    data<CrmCommission>(await apiClient.post(`/crm/commissions/${id}/payout`, { payoutReference })),
};
