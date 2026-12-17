import { expect, test } from '@playwright/test';
import { signInAsTestAdmin } from '../fixtures/auth';

const apiBaseUrl =
  process.env.PLAYWRIGHT_API_BASE_URL ?? 'http://127.0.0.1:18081/api/v1';

test('POS Chapa temporary stock reservation lifecycle: reserve 3 of 10 -> 7 available -> release restores 10; return page rejects unverified success', async ({
  page,
  request,
}) => {
  test.setTimeout(180_000);

  const apiErrors: string[] = [];
  page.on('response', (res) => {
    if (res.url().includes('/api/v1/') && res.status() >= 500) {
      apiErrors.push(`${res.status()} ${res.url()}`);
    }
  });

  await signInAsTestAdmin(page);
  const adminToken = await page.evaluate(() => localStorage.getItem('auth_token'));
  expect(adminToken).toBeTruthy();
  const authHeaders = { Authorization: `Bearer ${adminToken}` };

  const suffix = `${Date.now()}-${Math.floor(Math.random() * 1000)}`;

  // Resolve Main Branch & Main Warehouse
  const posCtxRes = await request.get(`${apiBaseUrl}/sales/pos-context`, { headers: authHeaders });
  expect(posCtxRes.ok()).toBeTruthy();
  const posCtx = (await posCtxRes.json()).data;
  const mainWarehouseId = Number(posCtx.warehouse.id);

  // Create category + product with 10 units in Main Warehouse
  const catRes = await request.post(`${apiBaseUrl}/categories`, {
    headers: authHeaders,
    data: { name: `ChapaE2ECat-${suffix}`, description: 'E2E reservation test' },
  });
  expect(catRes.ok()).toBeTruthy();
  const category = (await catRes.json()).data;

  const prodName = `Chapa Test Item ${suffix}`;
  const prodRes = await request.post(`${apiBaseUrl}/products`, {
    headers: authHeaders,
    data: {
      name: prodName,
      sku: `CHAPA-${suffix}`,
      unit: 'pcs',
      categoryId: category.id,
      purchasePrice: 50,
      sellingPrice: 100,
      initialQuantity: 10,
      reorderLevel: 2,
      warehouseId: mainWarehouseId,
    },
  });
  expect(prodRes.ok()).toBeTruthy();
  const product = (await prodRes.json()).data;

  // 1. Open POS and verify initial available stock is 10 pcs
  await page.goto('/sales/pos');
  const prodCard = page.getByRole('button', { name: prodName, exact: true });
  await expect(prodCard).toContainText('10 pcs');

  // 2. Create a pending CHAPA sale for 3 units (reserves 3 without deducting physical stock)
  const chapaSaleRes = await request.post(`${apiBaseUrl}/sales`, {
    headers: authHeaders,
    data: {
      paymentMethod: 'CHAPA',
      paymentStatus: 'UNPAID',
      idempotencyKey: `e2e-chapa-${suffix}`,
      items: [{ productId: product.id, quantity: 3, unitPrice: 100, discount: 0 }],
    },
  });
  expect(chapaSaleRes.status()).toBe(201);
  const chapaSale = (await chapaSaleRes.json()).data;
  expect(chapaSale.status).toBe('PENDING');
  expect(chapaSale.paymentStatus).toBe('UNPAID');

  // 3. Verify backend stock state: 10 physical / 3 reserved / 7 available
  const prodDuringRes = await request.get(`${apiBaseUrl}/products/${product.id}?warehouseId=${mainWarehouseId}`, {
    headers: authHeaders,
  });
  expect(prodDuringRes.ok()).toBeTruthy();
  const prodDuring = (await prodDuringRes.json()).data;
  expect(prodDuring.physicalQuantity).toBe(10);
  expect(prodDuring.reservedQuantity).toBe(3);
  expect(prodDuring.availableQuantity).toBe(7);
  expect(prodDuring.quantity).toBe(7);

  // 4. Reload POS and verify UI displays 7 pcs available and 3 reserved
  await page.reload();
  await expect(page.getByRole('button', { name: prodName, exact: true })).toContainText('7 pcs');
  await expect(page.getByRole('button', { name: prodName, exact: true })).toContainText('3 reserved');

  // 5. Attempting a CASH sale for 8 units while 3 are reserved must fail (400)
  const overSellRes = await request.post(`${apiBaseUrl}/sales`, {
    headers: authHeaders,
    data: {
      paymentMethod: 'CASH',
      paymentStatus: 'PAID',
      idempotencyKey: `e2e-oversell-${suffix}`,
      items: [{ productId: product.id, quantity: 8, unitPrice: 100, discount: 0 }],
    },
  });
  expect(overSellRes.status()).toBe(400);

  // 6. Visit Chapa return page with forged status=success and verify it does NOT show verified success
  await page.goto('/payments/chapa/return?status=success');
  await expect(page.getByText(/No transaction reference/i)).toBeVisible();
  await expect(page.getByText(/Payment verified/i)).not.toBeVisible();
  await page.getByRole('link', { name: /Back to POS/i }).click();
  await expect(page).toHaveURL(/\/sales\/pos$/);

  // 7. Request void + approve void (different approver or check release): create a second user to approve void
  const supervisorUsername = `sup_${suffix}`;
  const supervisorPass = `SupPass#${suffix}!`;
  const supRes = await request.post(`${apiBaseUrl}/users`, {
    headers: authHeaders,
    data: {
      username: supervisorUsername,
      firstName: 'Sup',
      lastName: 'User',
      email: `${supervisorUsername}@stockflow.local`,
      phone: '0911000001',
      employeeId: `SUP-${suffix}`.slice(0, 20),
      roleName: 'SUPERVISOR',
      branchId: posCtx.branch.id,
      branch: posCtx.branch.name,
      dateJoined: new Date().toISOString().slice(0, 10),
      password: supervisorPass,
      status: 'ACTIVE',
    },
  });
  expect(supRes.status()).toBe(201);

  const voidReqRes = await request.post(`${apiBaseUrl}/sales/${chapaSale.id}/void-request`, {
    headers: authHeaders,
    data: { reason: 'Customer abandoned Chapa checkout' },
  });
  expect(voidReqRes.ok()).toBeTruthy();

  const supLoginRes = await request.post(`${apiBaseUrl}/auth/login`, {
    data: { identifier: supervisorUsername, password: supervisorPass },
  });
  const supLoginBody = await supLoginRes.text();
  expect(supLoginRes.ok(), supLoginBody).toBeTruthy();
  const supToken = JSON.parse(supLoginBody).token;

  const voidApproveRes = await request.post(`${apiBaseUrl}/sales/${chapaSale.id}/void-approve`, {
    headers: { Authorization: `Bearer ${supToken}` },
    data: { note: 'Release abandoned Chapa reservation' },
  });
  expect(voidApproveRes.ok()).toBeTruthy();

  // 8. Verify POS stock is restored to 10 physical / 0 reserved / 10 available
  const prodAfterRes = await request.get(`${apiBaseUrl}/products/${product.id}?warehouseId=${mainWarehouseId}`, {
    headers: authHeaders,
  });
  expect(prodAfterRes.ok()).toBeTruthy();
  const prodAfter = (await prodAfterRes.json()).data;
  expect(prodAfter.physicalQuantity).toBe(10);
  expect(prodAfter.reservedQuantity).toBe(0);
  expect(prodAfter.availableQuantity).toBe(10);

  await page.goto('/sales/pos');
  await expect(page.getByRole('button', { name: prodName, exact: true })).toContainText('10 pcs');

  expect(apiErrors).toEqual([]);
});
