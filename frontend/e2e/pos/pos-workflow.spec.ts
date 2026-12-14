import { expect, test } from '@playwright/test';
import { signInAsTestAdmin } from '../fixtures/auth';

const apiBaseUrl =
  process.env.PLAYWRIGHT_API_BASE_URL ?? 'http://127.0.0.1:18081/api/v1';

test('POS end-to-end: branch default warehouse config, Super Admin & Cashier POS, real DB products & checkout', async ({
  page,
  request,
}) => {
  test.setTimeout(240_000);

  const apiErrors: string[] = [];
  page.on('response', (res) => {
    if (res.url().includes('/api/v1/') && res.status() >= 500) {
      apiErrors.push(`${res.status()} ${res.url()}`);
    }
  });

  // 1. Sign in as Super Admin
  await signInAsTestAdmin(page);
  const adminToken = await page.evaluate(() => localStorage.getItem('auth_token'));
  expect(adminToken).toBeTruthy();
  const authHeaders = { Authorization: `Bearer ${adminToken}` };

  const suffix = `${Date.now()}-${Math.floor(Math.random() * 1000)}`;
  const cashierUsername = `pos_cashier_${suffix}`;
  const cashierEmail = `${cashierUsername}@stockflow.local`;
  const cashierPassword = `CashierPass#${suffix}!`;

  // Ensure Main Branch & create a second branch + warehouse to verify multi-branch isolation and Settings
  const branchesRes = await request.get(`${apiBaseUrl}/organizations/branches`, {
    headers: authHeaders,
  });
  expect(branchesRes.ok()).toBeTruthy();
  const branches = (await branchesRes.json()) as Array<{
    id: string;
    code: string;
    name: string;
    defaultSellingWarehouseId?: number | null;
  }>;
  const mainBranch = branches.find((b) => b.code === 'MAIN') ?? branches[0];
  expect(mainBranch).toBeTruthy();

  const secBranchRes = await request.post(`${apiBaseUrl}/organizations/branches`, {
    headers: authHeaders,
    data: {
      code: `SEC_${suffix}`.slice(0, 20),
      name: `Secondary Branch ${suffix}`,
      address: 'Bole Road',
    },
  });
  expect(secBranchRes.status()).toBe(201);
  const secBranch = await secBranchRes.json();

  const secWhRes = await request.post(`${apiBaseUrl}/warehouses`, {
    headers: { ...authHeaders, 'X-Branch-Id': secBranch.id },
    data: { name: `Secondary Warehouse ${suffix}`, location: 'Bole' },
  });
  expect(secWhRes.ok()).toBeTruthy();
  const secWhEnv = await secWhRes.json();
  const secWh = secWhEnv.data ?? secWhEnv;

  // Resolve Main Warehouse id
  const mainWhRes = await request.get(
    `${apiBaseUrl}/organizations/branches/${encodeURIComponent(mainBranch.id)}/eligible-warehouses`,
    { headers: authHeaders },
  );
  expect(mainWhRes.ok()).toBeTruthy();
  const mainWarehouses = (await mainWhRes.json()) as Array<{ id: number; name: string }>;
  expect(mainWarehouses.length).toBeGreaterThanOrEqual(1);
  const mainWarehouse = mainWarehouses[0];

  // Create category & realistic products in Main Warehouse
  const catRes = await request.post(`${apiBaseUrl}/categories`, {
    headers: authHeaders,
    data: { name: `Electronics ${suffix}`, description: 'POS E2E category' },
  });
  expect(catRes.ok()).toBeTruthy();
  const catEnv = await catRes.json();
  const category = catEnv.data ?? catEnv;

  const prod1Name = `POS Printer ${suffix}`;
  const prod1Sku = `PRT-${suffix}`;
  const prod1Barcode = `9900${Date.now().toString().slice(-8)}`;
  const prod1Res = await request.post(`${apiBaseUrl}/products`, {
    headers: authHeaders,
    data: {
      name: prod1Name,
      sku: prod1Sku,
      barcode: prod1Barcode,
      unit: 'pcs',
      categoryId: category.id,
      purchasePrice: 1200,
      sellingPrice: 2000,
      initialQuantity: 8,
      reorderLevel: 2,
      warehouseId: mainWarehouse.id,
    },
  });
  expect(prod1Res.ok()).toBeTruthy();

  const prod2Name = `Thermal Paper ${suffix}`;
  const prod2Sku = `PAP-${suffix}`;
  const prod2Barcode = `9911${Date.now().toString().slice(-8)}`;
  const prod2Res = await request.post(`${apiBaseUrl}/products`, {
    headers: authHeaders,
    data: {
      name: prod2Name,
      sku: prod2Sku,
      barcode: prod2Barcode,
      unit: 'roll',
      categoryId: category.id,
      purchasePrice: 40,
      sellingPrice: 100,
      initialQuantity: 15,
      reorderLevel: 3,
      warehouseId: mainWarehouse.id,
    },
  });
  expect(prod2Res.ok()).toBeTruthy();

  // Create Cashier assigned to Main Branch
  const cashierRes = await request.post(`${apiBaseUrl}/users`, {
    headers: authHeaders,
    data: {
      username: cashierUsername,
      firstName: 'Abebe',
      lastName: 'Cashier',
      email: cashierEmail,
      phone: '0911223344',
      employeeId: `EMP-${suffix}`.slice(0, 20),
      roleName: 'CASHIER',
      branchId: mainBranch.id,
      branch: mainBranch.name,
      dateJoined: new Date().toISOString().slice(0, 10),
      password: cashierPassword,
      status: 'ACTIVE',
    },
  });
  expect(cashierRes.status(), await cashierRes.text()).toBe(201);

  // 2. Super Admin configures default selling warehouse in Settings
  await page.goto('/settings');
  await expect(page.getByText('Branches & POS Default Selling Warehouse')).toBeVisible();
  // Select default warehouse for Secondary Branch
  const secBranchCard = page
    .locator('div.rounded-lg')
    .filter({ hasText: secBranch.name })
    .filter({ has: page.getByLabel('Default Selling Warehouse') })
    .first();
  await expect(secBranchCard).toBeVisible();
  await secBranchCard.getByLabel('Default Selling Warehouse').selectOption(String(secWh.id));
  await expect(secBranchCard.getByText(`Default warehouse: ${secWh.name}`)).toBeVisible();

  // 3. Super Admin opens POS and completes a sale
  const posContextAdminPromise = page.waitForResponse((res) =>
    res.url().includes('/api/v1/sales/pos-context') && res.request().method() === 'GET',
  );
  await page.goto('/sales/pos');
  const posContextAdminRes = await posContextAdminPromise;
  expect(posContextAdminRes.status()).toBe(200);

  await expect(page.getByText('Selling Branch:').locator('..')).toContainText(mainBranch.name);
  await expect(page.getByText('Selling Warehouse:').locator('..')).toContainText(mainWarehouse.name);
  await expect(page.getByRole('button', { name: prod1Name, exact: true })).toBeVisible();
  await page.screenshot({ path: 'test-results/pos-superadmin.png', fullPage: true });

  await page.getByRole('button', { name: prod2Name, exact: true }).click();
  await page.getByPlaceholder('Cash given (ETB)').fill('200');
  const adminSalePromise = page.waitForResponse((res) =>
    res.url().endsWith('/api/v1/sales') && res.request().method() === 'POST',
  );
  await page.getByRole('button', { name: /Complete Sale/ }).click();
  expect((await adminSalePromise).status()).toBe(201);
  await expect(page.getByRole('heading', { name: 'Saved Sales Order' })).toBeVisible();
  await page.getByRole('button', { name: 'New Transaction' }).click();

  // 4. Sign out and sign in as Cashier
  await page.getByTitle('Sign out').click();
  await expect(page).toHaveURL(/\/login$/);

  await page.getByLabel('Email or Username').fill(cashierUsername);
  await page.getByLabel('Password', { exact: true }).fill(cashierPassword);
  await Promise.all([
    page.waitForURL('**/dashboard'),
    page.getByRole('button', { name: 'Sign In' }).click(),
  ]);

  // 5. Cashier opens POS -> automatic branch & warehouse, real products, barcode/search/category, checkout
  const cashierContextPromise = page.waitForResponse((res) =>
    res.url().includes('/api/v1/sales/pos-context') && res.request().method() === 'GET',
  );
  const cashierProductsPromise = page.waitForResponse((res) =>
    res.url().includes('/api/v1/products') &&
    res.url().includes(`warehouseId=${mainWarehouse.id}`) &&
    res.request().method() === 'GET',
  );
  await page.goto('/sales/pos');
  expect((await cashierContextPromise).status()).toBe(200);
  expect((await cashierProductsPromise).status()).toBe(200);

  await expect(page.getByText('Selling Branch:').locator('..')).toContainText(mainBranch.name);
  await expect(page.getByText('Selling Warehouse:').locator('..')).toContainText(mainWarehouse.name);

  // Category filter
  await page.getByRole('button', { name: `Electronics ${suffix}`, exact: true }).click();
  await expect(page.getByRole('button', { name: prod1Name, exact: true })).toBeVisible();

  // Barcode scan via Enter adds product to cart
  const searchInput = page.getByPlaceholder(/Search by product name, SKU, or barcode/);
  await searchInput.fill(prod1Barcode);
  await searchInput.press('Enter');
  await expect(page.getByRole('button', { name: 'Remove item' })).toBeVisible();

  // Also search by SKU for second product (stock should now be 14 after Super Admin bought 1)
  await searchInput.fill(prod2Sku);
  const prod2Card = page.getByRole('button', { name: prod2Name, exact: true });
  await expect(prod2Card).toContainText('14 roll');
  await prod2Card.click();

  // Subtotal = 2000 + 100 = 2100; 15% VAT = 315; Total = 2415
  await expect(page.getByText('Payable Total')).toBeVisible();
  await page.getByPlaceholder('Cash given (ETB)').fill('2500');
  await page.screenshot({ path: 'test-results/pos-cashier.png', fullPage: true });

  const cashierSalePromise = page.waitForResponse((res) =>
    res.url().endsWith('/api/v1/sales') && res.request().method() === 'POST',
  );
  await page.getByRole('button', { name: /Complete Sale/ }).click();
  const cashierSaleRes = await cashierSalePromise;
  expect(cashierSaleRes.status()).toBe(201);
  const cashierSaleBody = await cashierSaleRes.json();
  const createdSale = cashierSaleBody.data ?? cashierSaleBody;
  expect(createdSale.branchId).toBe(mainBranch.id);
  expect(createdSale.warehouseId).toBe(mainWarehouse.id);

  await expect(page.getByRole('heading', { name: 'Saved Sales Order' })).toBeVisible();
  await Promise.all([
    page.waitForURL(/\/sales\/\d+$/),
    page.getByRole('button', { name: 'View Order' }).click(),
  ]);
  await expect(page.getByText(mainBranch.name).first()).toBeVisible();
  await expect(page.getByText(mainWarehouse.name).first()).toBeVisible();

  // Revisit POS and verify warehouse stock decreased (prod1: 8 -> 7, prod2: 14 -> 13)
  await page.goto('/sales/pos');
  await expect(page.getByRole('button', { name: prod1Name, exact: true })).toContainText('7 pcs');
  await expect(page.getByRole('button', { name: prod2Name, exact: true })).toContainText('13 roll');

  expect(apiErrors).toEqual([]);
});
