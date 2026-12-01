import { expect, test } from '@playwright/test';
import { signInAsTestAdmin } from './fixtures/auth';

const apiBaseUrl =
  process.env.PLAYWRIGHT_API_BASE_URL ?? 'http://127.0.0.1:18081/api/v1';

test('POS receipt View Order opens detail page with persisted branch & warehouse, and Expenses can be recorded & approved', async ({
  page,
  request,
}) => {
  await signInAsTestAdmin(page);
  await page.goto('/products');

  const suffix = `${Date.now()}-${Math.floor(Math.random() * 1000)}`;
  const name = `E2E ERP Product ${suffix}`;
  const sku = `ERP-${suffix}`;
  let productId: number | undefined;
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

    await expect(
      page.getByRole('heading', { name: 'Saved Sales Order' }),
    ).toBeVisible();
    await page.getByRole('button', { name: 'View Order' }).click();
    await expect(page).toHaveURL(/\/sales\/\d+$/);
    await expect(page.getByText('Main Branch')).toBeVisible();
    await expect(page.getByText('Main Warehouse')).toBeVisible();

    // 3. Visit AI Forecasting Dashboard and verify real backend load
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
  } finally {
    if (productId && token) {
      await request.delete(`${apiBaseUrl}/products/${productId}`, {
        headers: { Authorization: `Bearer ${token}` },
      });
    }
  }
});
