import { expect, test } from '@playwright/test';
import { signInAsTestAdmin } from '../fixtures/auth';

const apiBaseUrl =
  process.env.PLAYWRIGHT_API_BASE_URL ?? 'http://127.0.0.1:18081/api/v1';

test('creates inventory, sells through POS, verifies persistence and stock, and cleans up the product', async ({
  page,
  request,
}) => {
  await signInAsTestAdmin(page);
  await page.goto('/products');

  const suffix = `${Date.now()}-${Math.floor(Math.random() * 1000)}`;
  const name = `E2E Stock Product ${suffix}`;
  const sku = `E2E-${suffix}`;
  let productId: number | undefined;
  let token: string | null = null;

  try {
    await page.getByRole('button', { name: 'Add Product' }).click();
    await page.getByLabel('Product Name').fill(name);
    await page.getByLabel('SKU').fill(sku);
    await page.getByLabel('Category').selectOption({ label: 'General' });
    await page.getByLabel('Purchase Price (ETB)').fill('25');
    await page.getByLabel('Selling Price (ETB)').fill('40');
    await page.getByLabel('Opening Quantity (Initial Stock)').fill('7');
    await page.getByLabel('Reorder Level').fill('2');

    const createResponsePromise = page.waitForResponse((response) =>
      response.url().endsWith('/api/v1/products') &&
      response.request().method() === 'POST',
    );
    await page.getByRole('button', { name: 'Save Product' }).click();
    const createResponse = await createResponsePromise;
    expect(createResponse.ok()).toBeTruthy();
    const envelope = await createResponse.json();
    const created = envelope.data ?? envelope;
    productId = Number(created.id);
    expect(created.sku).toBe(sku);
    expect(Number(created.quantity)).toBe(7);

    await expect(page.getByText(name, { exact: true })).toBeVisible();
    await expect(page.getByText('7 on hand', { exact: true })).toBeVisible();

    token = await page.evaluate(() => localStorage.getItem('auth_token'));
    expect(token).toBeTruthy();
    const persistedResponse = await request.get(
      `${apiBaseUrl}/products?search=${encodeURIComponent(sku)}`,
      { headers: { Authorization: `Bearer ${token}` } },
    );
    expect(persistedResponse.ok()).toBeTruthy();
    const persistedEnvelope = await persistedResponse.json();
    const pageData = persistedEnvelope.data ?? persistedEnvelope;
    const persistedProducts = pageData.content ?? pageData;
    expect(persistedProducts).toEqual(
      expect.arrayContaining([expect.objectContaining({ sku, name })]),
    );

    await page.goto('/sales/pos');
    await page.getByPlaceholder('Search by product name or SKU...').fill(sku);
    await page.getByRole('button', { name, exact: true }).click();
    await expect(page.getByText('Cart is empty')).toHaveCount(0);
    await page.getByPlaceholder('Cash given (ETB)').fill('50');

    const saleResponsePromise = page.waitForResponse((response) =>
      response.url().endsWith('/api/v1/sales') &&
      response.request().method() === 'POST',
    );
    await page.getByRole('button', { name: /Complete Sale/ }).click();
    const saleResponse = await saleResponsePromise;
    expect(saleResponse.status()).toBe(201);
    const saleEnvelope = await saleResponse.json();
    const sale = saleEnvelope.data ?? saleEnvelope;
    expect(sale.orderNumber).toMatch(/^SO-/);
    expect(sale.cashier.name).toBeTruthy();
    expect(sale.warehouseId).toBeTruthy();
    expect(sale.branchName).toBeTruthy();
    expect(sale.organizationId).toBeTruthy();
    await expect(
      page.getByRole('heading', { name: 'Saved Sales Order' }),
    ).toBeVisible();

    const afterSaleResponse = await request.get(
      `${apiBaseUrl}/products?search=${encodeURIComponent(sku)}`,
      { headers: { Authorization: `Bearer ${token}` } },
    );
    expect(afterSaleResponse.ok()).toBeTruthy();
    const afterSaleEnvelope = await afterSaleResponse.json();
    const afterSalePage = afterSaleEnvelope.data ?? afterSaleEnvelope;
    const afterSaleProducts = afterSalePage.content ?? afterSalePage;
    expect(afterSaleProducts).toEqual(
      expect.arrayContaining([expect.objectContaining({ sku, quantity: 6 })]),
    );
  } finally {
    if (productId && token) {
      const cleanupResponse = await request.delete(
        `${apiBaseUrl}/products/${productId}`,
        { headers: { Authorization: `Bearer ${token}` } },
      );
      expect(cleanupResponse.ok()).toBeTruthy();
    }
  }
});
