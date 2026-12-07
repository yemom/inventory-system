import { expect, test } from '@playwright/test';
import { signInAsTestAdmin } from './fixtures/auth';

test('HR, CRM, and manufacturing pages load persisted backend records', async ({ page }) => {
  await signInAsTestAdmin(page);
  const serverErrors: string[] = [];
  page.on('response', response => {
    if (response.url().includes('/api/v1/') && response.status() >= 500) {
      serverErrors.push(`${response.status()} ${response.url()}`);
    }
  });

  const hrSummary = page.waitForResponse(response =>
    response.url().endsWith('/api/v1/hr/summary') && response.request().method() === 'GET',
  );
  await page.goto('/hr');
  await expect(page.getByRole('heading', { name: 'Human Resources' })).toBeVisible();
  expect((await hrSummary).status()).toBe(200);
  await expect(page.getByRole('heading', { name: 'Attendance records', exact: true })).toBeVisible();

  const crmLeads = page.waitForResponse(response =>
    response.url().endsWith('/api/v1/crm/leads') && response.request().method() === 'GET',
  );
  await page.goto('/crm');
  await expect(page.getByRole('heading', { name: 'CRM & Advanced Sales' })).toBeVisible();
  expect((await crmLeads).status()).toBe(200);
  await expect(page.getByRole('heading', { name: 'Sales opportunities' })).toBeVisible();

  const bomList = page.waitForResponse(response =>
    response.url().endsWith('/api/v1/manufacturing/boms') && response.request().method() === 'GET',
  );
  const orderList = page.waitForResponse(response =>
    response.url().endsWith('/api/v1/manufacturing/orders') && response.request().method() === 'GET',
  );
  await page.goto('/manufacturing');
  await expect(page.getByRole('heading', { name: 'Manufacturing' })).toBeVisible();
  expect((await bomList).status()).toBe(200);
  expect((await orderList).status()).toBe(200);
  await expect(page.getByRole('heading', { name: 'Production orders', exact: true })).toBeVisible();

  expect(serverErrors).toEqual([]);
});
