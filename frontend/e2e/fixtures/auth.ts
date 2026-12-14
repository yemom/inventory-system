import { expect, type Page } from '@playwright/test';

export async function signInAsTestAdmin(page: Page): Promise<void> {
  await page.goto('/login');
  await page.getByLabel('Email or Username').fill(
    process.env.E2E_ADMIN_USERNAME ?? 'superadmin',
  );
  await page.getByLabel('Password', { exact: true }).fill(
    process.env.E2E_ADMIN_PASSWORD ?? 'TestsOnly-7f3a91c4-SuperAdmin',
  );

  await Promise.all([
    page.waitForURL('**/dashboard'),
    page.getByRole('button', { name: 'Sign In' }).click(),
  ]);
  await expect(page.getByText('Active Role:')).toContainText('SUPER_ADMIN');
}
