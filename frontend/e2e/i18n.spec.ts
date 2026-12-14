import { expect, test } from '@playwright/test';
import { signInAsTestAdmin } from './fixtures/auth';

test('switches language across pages and preserves it through refresh and sign-out', async ({
  page,
}) => {
  await signInAsTestAdmin(page);

  const languageSelector = page.getByRole('combobox').first();
  await expect(languageSelector).toHaveValue('en');
  await languageSelector.selectOption('am-ET');
  await expect(page.locator('html')).toHaveAttribute('lang', 'am-ET');
  await expect(page.getByText('ዳሽቦርድ').first()).toBeVisible();

  await page.goto('/products');
  await expect(page.getByRole('heading', { name: 'ምርቶች' })).toBeVisible();
  await page.goto('/sales/pos');
  await expect(page.getByRole('heading', { name: 'የሽያጭ ቦታ' })).toBeVisible();
  await page.goto('/settings');
  await expect(page.getByRole('heading', { name: 'ቅንብሮች' })).toBeVisible();

  await page.reload();
  await expect(page.getByRole('combobox').first()).toHaveValue('am-ET');
  await page.getByTitle('ውጣ').click();
  await expect(page).toHaveURL(/\/login$/);
  await expect(page.locator('html')).toHaveAttribute('lang', 'am-ET');

  await page.locator('#username').fill(
    process.env.E2E_ADMIN_USERNAME ?? 'superadmin',
  );
  await page.locator('#password').fill(
    process.env.E2E_ADMIN_PASSWORD ?? 'TestsOnly-7f3a91c4-SuperAdmin',
  );
  await Promise.all([
    page.waitForURL('**/dashboard'),
    page.getByRole('button', { name: 'ግባ' }).click(),
  ]);
  await expect(page.getByText('ዳሽቦርድ').first()).toBeVisible();
  await page.getByRole('combobox').first().selectOption('en');
  await expect(page.locator('html')).toHaveAttribute('lang', 'en');
  await expect(page.getByText('Dashboard').first()).toBeVisible();
});
