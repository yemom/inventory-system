'use client';

import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowRightLeft, BadgePercent, Handshake, Plus } from 'lucide-react';
import Button from '@/components/ui/Button';
import DataTable, { type Column } from '@/components/ui/DataTable';
import Input from '@/components/ui/Input';
import PageHeader from '@/components/ui/PageHeader';
import QueryErrorNotice from '@/components/ui/QueryErrorNotice';
import Select from '@/components/ui/Select';
import StatCard from '@/components/ui/StatCard';
import { useToast } from '@/components/ui/ToastProvider';
import { crmApi, type CrmCommission, type CrmLead, type CrmOpportunity, type CrmQuotation } from '@/lib/api/crmApi';
import { productsApi } from '@/lib/api/productsApi';
import { extractErrorMessage } from '@/lib/api/response';

const money = (value: number) => new Intl.NumberFormat('en-ET', {
  style: 'currency', currency: 'ETB', maximumFractionDigits: 2,
}).format(value ?? 0);

export default function CrmPage() {
  const queryClient = useQueryClient();
  const { toast } = useToast();
  const [contactName, setContactName] = useState('');
  const [companyName, setCompanyName] = useState('');
  const [email, setEmail] = useState('');
  const [leadValue, setLeadValue] = useState('');
  const [commissionRate, setCommissionRate] = useState('0');
  const [opportunityId, setOpportunityId] = useState('');
  const [productId, setProductId] = useState('');
  const [quantity, setQuantity] = useState('1');
  const [unitPrice, setUnitPrice] = useState('');
  const [discount, setDiscount] = useState('0');
  const [validUntil, setValidUntil] = useState('');
  const [payoutId, setPayoutId] = useState<number | null>(null);
  const [payoutReference, setPayoutReference] = useState('');

  const leads = useQuery({ queryKey: ['crm-leads'], queryFn: crmApi.leads });
  const opportunities = useQuery({ queryKey: ['crm-opportunities'], queryFn: crmApi.opportunities });
  const quotations = useQuery({ queryKey: ['crm-quotations'], queryFn: crmApi.quotations });
  const commissions = useQuery({ queryKey: ['crm-commissions'], queryFn: crmApi.commissions });
  const products = useQuery({ queryKey: ['crm-products'], queryFn: () => productsApi.list() });
  const refresh = async () => Promise.all([
    queryClient.invalidateQueries({ queryKey: ['crm-leads'] }),
    queryClient.invalidateQueries({ queryKey: ['crm-opportunities'] }),
    queryClient.invalidateQueries({ queryKey: ['crm-quotations'] }),
    queryClient.invalidateQueries({ queryKey: ['crm-commissions'] }),
  ]);
  const createLead = useMutation({
    mutationFn: () => crmApi.createLead({
      contactName, companyName: companyName || undefined,
      email: email || undefined, expectedValue: Number(leadValue || 0),
    }),
    onSuccess: async () => {
      await refresh();
      setContactName('');
      setCompanyName('');
      setEmail('');
      setLeadValue('');
      toast('success', 'Lead created');
    },
    onError: error => toast('error', 'Lead creation failed', extractErrorMessage(error)),
  });
  const convertLead = useMutation({
    mutationFn: (lead: CrmLead) => crmApi.convertLead(lead.id, {
      title: `Opportunity — ${lead.companyName || lead.contactName}`,
      amount: lead.expectedValue,
      commissionRate: Number(commissionRate || 0),
    }),
    onSuccess: async () => {
      await refresh();
      toast('success', 'Lead converted to opportunity');
    },
    onError: error => toast('error', 'Lead conversion failed', extractErrorMessage(error)),
  });
  const createQuote = useMutation({
    mutationFn: () => crmApi.createQuotation({
      opportunityId: Number(opportunityId),
      validUntil: validUntil || undefined,
      discount: Number(discount || 0),
      items: [{
        productId: Number(productId),
        quantity: Number(quantity),
        unitPrice: Number(unitPrice),
      }],
    }),
    onSuccess: async () => {
      await refresh();
      toast('success', 'Quotation created');
    },
    onError: error => toast('error', 'Quotation creation failed', extractErrorMessage(error)),
  });
  const updateQuote = useMutation({
    mutationFn: ({ id, status }: { id: number; status: 'SENT' | 'ACCEPTED' | 'REJECTED' }) =>
      crmApi.updateQuotationStatus(id, status),
    onSuccess: async (_, variables) => {
      await refresh();
      toast('success', `Quotation marked ${variables.status.toLowerCase()}`);
    },
    onError: error => toast('error', 'Quotation update failed', extractErrorMessage(error)),
  });
  const convertQuote = useMutation({
    mutationFn: crmApi.convertQuotation,
    onSuccess: async () => {
      await refresh();
      toast('success', 'Quotation converted to an unpaid sale');
    },
    onError: error => toast('error', 'Sale conversion failed', extractErrorMessage(error)),
  });
  const payCommission = useMutation({
    mutationFn: () => crmApi.recordPayout(payoutId!, payoutReference),
    onSuccess: async () => {
      await refresh();
      setPayoutId(null);
      setPayoutReference('');
      toast('success', 'Manual payout reference recorded');
    },
    onError: error => toast('error', 'Payout recording failed', extractErrorMessage(error)),
  });

  const productOptions = (products.data ?? []).filter(product => product.active).map(product => ({
    value: String(product.id), label: `${product.name} (${product.sku})`,
  }));
  const selectedProduct = products.data?.find(product => String(product.id) === productId);
  const opportunityOptions = (opportunities.data ?? []).filter(item =>
    item.customerId && item.stage !== 'LOST' && item.stage !== 'WON',
  ).map(item => ({ value: String(item.id), label: `${item.title} — ${item.customerName}` }));
  const loadErrors = [
    { resource: 'Leads', failed: leads.isError, error: leads.error },
    { resource: 'Opportunities', failed: opportunities.isError, error: opportunities.error },
    { resource: 'Quotations', failed: quotations.isError, error: quotations.error },
    { resource: 'Commissions', failed: commissions.isError, error: commissions.error },
    { resource: 'Products', failed: products.isError, error: products.error },
  ];

  const leadColumns: Column<CrmLead>[] = [
    { key: 'leadNumber', label: 'Lead' },
    { key: 'contactName', label: 'Contact' },
    { key: 'companyName', label: 'Company' },
    { key: 'status', label: 'Status' },
    { key: 'expectedValue', label: 'Expected value', render: value => money(Number(value)) },
  ];
  const opportunityColumns: Column<CrmOpportunity>[] = [
    { key: 'opportunityNumber', label: 'Opportunity' },
    { key: 'title', label: 'Title' },
    { key: 'customerName', label: 'Customer' },
    { key: 'stage', label: 'Stage' },
    { key: 'amount', label: 'Amount', render: value => money(Number(value)) },
    { key: 'commissionRate', label: 'Commission', render: value => `${value ?? 0}%` },
  ];
  const quotationColumns: Column<CrmQuotation>[] = [
    { key: 'quoteNumber', label: 'Quote' },
    { key: 'opportunityTitle', label: 'Opportunity' },
    { key: 'customerName', label: 'Customer' },
    { key: 'status', label: 'Status' },
    { key: 'total', label: 'Total', render: value => money(Number(value)) },
    { key: 'validUntil', label: 'Valid until' },
  ];
  const commissionColumns: Column<CrmCommission>[] = [
    { key: 'opportunityTitle', label: 'Opportunity' },
    { key: 'saleOrderNumber', label: 'Sale' },
    { key: 'ownerName', label: 'Owner' },
    { key: 'commissionAmount', label: 'Earned', render: value => money(Number(value)) },
    { key: 'status', label: 'Status' },
    { key: 'payoutReference', label: 'Payout reference' },
  ];

  return (
    <div className="space-y-6">
      <PageHeader title="CRM & Advanced Sales" subtitle="Manage leads, customer-linked opportunities, tax-aware quotations, sales conversion, and manual commission records." />
      <QueryErrorNotice errors={loadErrors} />
      <div className="grid gap-4 sm:grid-cols-3">
        <StatCard title="Open leads" value={leads.data?.filter(item => item.status !== 'CONVERTED' && item.status !== 'DISQUALIFIED').length ?? '…'} icon={<Handshake size={20} />} color="blue" />
        <StatCard title="Open opportunities" value={opportunities.data?.filter(item => !['WON', 'LOST'].includes(item.stage)).length ?? '…'} icon={<ArrowRightLeft size={20} />} color="purple" />
        <StatCard title="Earned commissions" value={money(commissions.data?.filter(item => item.status === 'EARNED').reduce((sum, item) => sum + item.commissionAmount, 0) ?? 0)} icon={<BadgePercent size={20} />} color="emerald" />
      </div>

      <section className="grid gap-6 xl:grid-cols-2">
        <form className="grid gap-3 rounded-xl border border-gray-200 bg-white p-4 md:grid-cols-2 dark:border-gray-700 dark:bg-gray-800"
          onSubmit={event => { event.preventDefault(); createLead.mutate(undefined); }}>
          <h2 className="font-semibold md:col-span-2">Create lead</h2>
          <Input label="Contact name" value={contactName} onChange={event => setContactName(event.target.value)} required />
          <Input label="Company" value={companyName} onChange={event => setCompanyName(event.target.value)} />
          <Input label="Email" type="email" value={email} onChange={event => setEmail(event.target.value)} />
          <Input label="Expected value (ETB)" type="number" min="0" step="0.01" value={leadValue} onChange={event => setLeadValue(event.target.value)} />
          <Input label="Commission rate (%) for converted opportunity" type="number" min="0" max="100" step="0.01" value={commissionRate} onChange={event => setCommissionRate(event.target.value)} />
          <div className="flex items-end"><Button type="submit" disabled={!contactName.trim() || createLead.isPending} loading={createLead.isPending}><Plus size={14} />Create lead</Button></div>
        </form>

        <form className="grid gap-3 rounded-xl border border-gray-200 bg-white p-4 md:grid-cols-2 dark:border-gray-700 dark:bg-gray-800"
          onSubmit={event => { event.preventDefault(); createQuote.mutate(undefined); }}>
          <h2 className="font-semibold md:col-span-2">Create quotation</h2>
          <Select label="Customer opportunity" options={opportunityOptions} placeholder="Select opportunity" value={opportunityId} onChange={event => setOpportunityId(event.target.value)} required />
          <Select label="Product" options={productOptions} placeholder="Select product" value={productId} onChange={event => {
            const product = products.data?.find(item => String(item.id) === event.target.value);
            setProductId(event.target.value);
            setUnitPrice(product ? String(product.sellingPrice) : '');
          }} required />
          <Input label="Quantity" type="number" min="1" step="1" value={quantity} onChange={event => setQuantity(event.target.value)} required />
          <Input label="Unit price (ETB)" type="number" min="0.01" step="0.01" value={unitPrice} onChange={event => setUnitPrice(event.target.value)} required />
          <Input label="Discount (ETB)" type="number" min="0" step="0.01" value={discount} onChange={event => setDiscount(event.target.value)} />
          <Input label="Valid until" type="date" value={validUntil} onChange={event => setValidUntil(event.target.value)} />
          <p className="text-xs text-gray-500 md:col-span-2">Tax is calculated from the active backend tax configuration. Selected product: {selectedProduct?.name ?? 'none'}.</p>
          <div><Button type="submit" disabled={!opportunityId || !productId || !Number(quantity) || !Number(unitPrice) || createQuote.isPending} loading={createQuote.isPending}><Plus size={14} />Create quote</Button></div>
        </form>
      </section>

      <section className="space-y-3">
        <h2 className="font-semibold">Lead pipeline</h2>
        <DataTable columns={leadColumns} data={leads.data ?? []} loading={leads.isLoading} searchable
          actions={lead => lead.status !== 'CONVERTED' && lead.status !== 'DISQUALIFIED'
            ? <Button size="sm" onClick={() => convertLead.mutate(lead)} disabled={convertLead.isPending}>Convert</Button>
            : null}
          emptyTitle="No leads recorded" />
      </section>
      <section className="space-y-3">
        <h2 className="font-semibold">Sales opportunities</h2>
        <DataTable columns={opportunityColumns} data={opportunities.data ?? []} loading={opportunities.isLoading} searchable emptyTitle="No opportunities recorded" />
      </section>
      <section className="space-y-3">
        <h2 className="font-semibold">Quotations</h2>
        <DataTable columns={quotationColumns} data={quotations.data ?? []} loading={quotations.isLoading} searchable
          actions={quote => (
            <div className="flex justify-end gap-1">
              {quote.status === 'DRAFT' && <Button size="sm" variant="outline" onClick={() => updateQuote.mutate({ id: quote.id, status: 'SENT' })}>Mark sent</Button>}
              {quote.status === 'SENT' && <Button size="sm" variant="outline" onClick={() => updateQuote.mutate({ id: quote.id, status: 'ACCEPTED' })}>Accept</Button>}
              {quote.status === 'ACCEPTED' && <Button size="sm" onClick={() => convertQuote.mutate(quote.id)} disabled={convertQuote.isPending}>Convert to sale</Button>}
            </div>
          )}
          emptyTitle="No quotations recorded" />
      </section>
      <section className="space-y-3">
        <h2 className="font-semibold">Commissions</h2>
        {payoutId !== null && (
          <form className="flex flex-wrap items-end gap-3 rounded-lg bg-blue-50 p-3 dark:bg-blue-950/30"
            onSubmit={event => { event.preventDefault(); payCommission.mutate(); }}>
            <Input label="Manual payout reference" value={payoutReference} onChange={event => setPayoutReference(event.target.value)} required />
            <Button type="submit" disabled={!payoutReference.trim() || payCommission.isPending} loading={payCommission.isPending}>Record payout</Button>
            <Button type="button" variant="outline" onClick={() => setPayoutId(null)}>Cancel</Button>
          </form>
        )}
        <DataTable columns={commissionColumns} data={commissions.data ?? []} loading={commissions.isLoading} searchable
          actions={commission => commission.status === 'EARNED'
            ? <Button size="sm" variant="outline" onClick={() => setPayoutId(commission.id)}>Record manual payout</Button>
            : null}
          emptyTitle="No commissions earned yet" />
        <p className="text-xs text-gray-500">Payout recording stores the externally completed payout reference; it does not initiate a bank transfer.</p>
      </section>
    </div>
  );
}
