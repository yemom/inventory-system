import { expect, test } from '@playwright/test';
import { signInAsTestAdmin } from './fixtures/auth';

const apiBaseUrl =
  process.env.PLAYWRIGHT_API_BASE_URL ?? 'http://127.0.0.1:18081/api/v1';

test('sales, purchases, payments, and finance pages use persisted backend data', async ({
  page,
  request,
}) => {
  test.setTimeout(480_000);
  await signInAsTestAdmin(page);
  const apiServerErrors: string[] = [];
  page.on('response', (response) => {
    if (response.url().includes('/api/v1/') && response.status() >= 500) {
      apiServerErrors.push(`${response.status()} ${response.url()}`);
    }
  });
  await page.goto('/products');

  const suffix = `${Date.now()}-${Math.floor(Math.random() * 1000)}`;
  const name = `E2E ERP Product ${suffix}`;
  const sku = `ERP-${suffix}`;
  const supplierName = `E2E Supplier ${suffix}`;
  let productId: number | undefined;
  let purchaseOrderId: number | undefined;
  const token = await page.evaluate(() => localStorage.getItem('auth_token'));

  try {
    // 1. Create product with opening stock
    await page.getByRole('button', { name: 'Add Product' }).click();
    await page.getByLabel('Product Name').fill(name);
    await page.getByLabel('SKU').fill(sku);
    await page.getByLabel('Category').selectOption({ label: 'General' });
    await page.getByLabel('Purchase Price (ETB)').fill('20');
    await page.getByLabel('Selling Price (ETB)').fill('50');
    await page.getByLabel('Opening Quantity (Initial Stock)').fill('10');
    await page.getByLabel('Reorder Level').fill('2');

    const createResponsePromise = page.waitForResponse((response) =>
      response.url().endsWith('/api/v1/products') &&
      response.request().method() === 'POST',
    );
    await page.getByRole('button', { name: 'Save Product' }).click();
    const createResponse = await createResponsePromise;
    expect(createResponse.ok()).toBeTruthy();
    const createdEnvelope = await createResponse.json();
    productId = Number((createdEnvelope.data ?? createdEnvelope).id);

    // 2. Complete POS sale and navigate via "View Order" on the receipt modal
    await page.goto('/sales/pos');
    await page.getByPlaceholder(/Search by product name/).fill(sku);
    await page.getByRole('button', { name, exact: true }).click();
    await page.getByPlaceholder('Cash given (ETB)').fill('60');

    const saleResponsePromise = page.waitForResponse((response) =>
      response.url().endsWith('/api/v1/sales') &&
      response.request().method() === 'POST',
    );
    await page.getByRole('button', { name: /Complete Sale/ }).click();
    const saleResponse = await saleResponsePromise;
    expect(saleResponse.status()).toBe(201);
    const saleEnvelope = await saleResponse.json();
    const sale = saleEnvelope.data ?? saleEnvelope;
    const saleOrderNumber = sale.orderNumber;

    await expect(
      page.getByRole('heading', { name: 'Saved Sales Order' }),
    ).toBeVisible();
    await page.getByRole('button', { name: 'View Order' }).click();
    // Next's client-side router renders the detail page before the browser's
    // `load` event used by waitForURL. Assert on the actual destination view so
    // this checks the customer-visible workflow without waiting on a full load.
    await expect(
      page.getByRole('heading', { name: `Order ${saleOrderNumber}` }),
    ).toBeVisible();
    await expect(page.getByText('Main Branch')).toBeVisible();
    await expect(page.getByText('Main Warehouse')).toBeVisible();

    // Verify the finance ledger reads the persisted sale payment.
    const paymentsResponsePromise = page.waitForResponse((response) =>
      response.url().includes('/api/v1/payments?') &&
      response.request().method() === 'GET',
    );
    await page.goto('/finance/payments');
    await expect(page.getByRole('heading', { name: 'Payments' })).toBeVisible();
    const paymentsEnvelope = await (await paymentsResponsePromise).json();
    const paymentsPage = paymentsEnvelope.data ?? paymentsEnvelope;
    const salePayment = paymentsPage.content.find(
      (payment: { orderReference?: string }) => payment.orderReference === saleOrderNumber,
    );
    expect(salePayment).toBeDefined();
    await expect(page.getByText(salePayment.reference, { exact: true })).toBeVisible();

    // Create a purchase order using the actual supplier, product and warehouse
    // records. Order creation alone must not claim that inventory was received.
    const supplierResponse = await request.post(`${apiBaseUrl}/suppliers`, {
      headers: { Authorization: `Bearer ${token}` },
      data: { companyName: supplierName },
    });
    expect(supplierResponse.status()).toBe(201);
    await page.goto('/purchases/new');
    await expect(page.getByRole('heading', { name: 'New Purchase Order' })).toBeVisible();
    await page.getByLabel('Supplier / Vendor').selectOption({ label: supplierName });
    await page.locator('tbody select').first().selectOption({ label: `${name} (${sku})` });
    const purchaseResponsePromise = page.waitForResponse((response) =>
      response.url().endsWith('/api/v1/purchases') &&
      response.request().method() === 'POST',
    );
    await page.getByRole('button', { name: 'Save Purchase' }).click();
    const purchaseResponse = await purchaseResponsePromise;
    expect(purchaseResponse.status()).toBe(201);
    const purchaseEnvelope = await purchaseResponse.json();
    const purchase = purchaseEnvelope.data ?? purchaseEnvelope;
    purchaseOrderId = Number(purchase.id);

    await page.goto('/purchases');
    await expect(page.getByRole('heading', { name: 'Purchases' })).toBeVisible();
    const purchaseRow = page.locator('tr', { hasText: supplierName });
    await expect(purchaseRow).toBeVisible();
    if (String(purchase.status).toUpperCase() === 'DRAFT') {
      await purchaseRow.getByRole('button', { name: 'Approve' }).click();
      await expect(purchaseRow.getByText('ORDERED')).toBeVisible();
    }
    await purchaseRow.getByRole('button', { name: 'Receive' }).click();
    await page.getByRole('button', { name: 'Receive goods' }).click();
    await expect(purchaseRow.getByText('RECEIVED')).toBeVisible();

    // The received order is now a real payable, linked to the supplier.
    await page.goto('/finance/payables');
    await expect(page.getByRole('heading', { name: 'Payables' })).toBeVisible();
    const payableOrderRow = page
      .getByRole('table')
      .nth(1)
      .getByRole('row', { name: new RegExp(purchase.orderNumber) });
    await expect(payableOrderRow).toBeVisible();
    await expect(payableOrderRow).toContainText(supplierName);
    await expect(payableOrderRow).toContainText(/20\.00/);
    await payableOrderRow.getByRole('button', { name: 'Pay this order' }).click();

    const payableDialog = page.getByRole('dialog');
    await expect(payableDialog).toBeVisible();
    await expect(payableDialog.getByRole('combobox').first()).toHaveValue(
      String(purchaseOrderId),
    );
    await expect(payableDialog.getByLabel(/Amount paid/i)).toHaveValue(
      String(purchase.totalAmount),
    );
    await payableDialog.getByRole('button', { name: 'Cancel' }).click();

    // Visit AI Forecasting Dashboard and verify real backend load.
    await page.goto('/reports/ai');
    await expect(
      page.getByRole('heading', { name: 'Forecast & AI Alerts' }),
    ).toBeVisible();

    // 4. Record an Expense and approve it in Finance -> Expenses
    await page.goto('/finance/expenses');
    const expenseDesc = `E2E Expense ${suffix}`;
    await page.getByRole('button', { name: 'Record Expense' }).click();
    await page.getByLabel('Category').selectOption('Utilities');
    await page.getByLabel('Description').fill(expenseDesc);
    await page.getByLabel('Amount (ETB)').fill('250');

    const createExpPromise = page.waitForResponse((response) =>
      response.url().endsWith('/api/v1/expenses') &&
      response.request().method() === 'POST',
    );
    await page.getByRole('button', { name: 'Save' }).click();
    expect((await createExpPromise).ok()).toBeTruthy();

    await expect(page.getByText(expenseDesc)).toBeVisible();
    const row = page.locator('tr', { hasText: expenseDesc });
    await expect(row.getByText('PENDING')).toBeVisible();

    const approveExpPromise = page.waitForResponse((response) =>
      /\/api\/v1\/expenses\/\d+\/approve$/.test(response.url()) &&
      response.request().method() === 'POST',
    );
    await row.getByRole('button', { name: 'Approve expense' }).click();
    expect((await approveExpPromise).ok()).toBeTruthy();
    await expect(row.getByText('APPROVED')).toBeVisible();

    // Load every finance/accounting view with the real test database and fail
    // on server errors rather than mistaking a blank/error state for no data.
    for (const route of [
      '/finance',
      '/finance/payments',
      '/finance/expenses',
      '/finance/receivables',
      '/finance/payables',
      '/finance/profit-loss',
      '/accountant',
      '/accountant/chart-of-accounts',
      '/accountant/journal',
      '/accountant/ledger',
      '/accountant/trial-balance',
      '/accountant/profit-loss',
      '/accountant/balance-sheet',
      '/accountant/cash-flow',
      '/accountant/banking',
      '/accountant/periods',
      '/accountant/reconciliation',
      '/accountant/credit-notes',
      '/accountant/tax-compliance',
      '/accountant/payroll',
    ]) {
      await page.goto(route, { waitUntil: 'domcontentloaded' });
      await expect(page.locator('h1').first()).toBeVisible();
    }

    expect(apiServerErrors).toEqual([]);
  } finally {
    if (productId && token && !purchaseOrderId) {
      await request.delete(`${apiBaseUrl}/products/${productId}`, {
        headers: { Authorization: `Bearer ${token}` },
      });
    }
  }
});
