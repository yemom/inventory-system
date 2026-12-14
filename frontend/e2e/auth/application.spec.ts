import { expect, test } from '@playwright/test';
import { signInAsTestAdmin } from '../fixtures/auth';

test('redirects unauthenticated users from accountant pages to sign in', async ({ page }) => {
  await page.goto('/accountant');
  await expect(page).toHaveURL(/\/login$/);
  await expect(
    page.getByRole('heading', { name: 'Welcome back' }),
  ).toBeVisible();
});

test('test administrator can sign in and use accountant, payroll, and tax dashboard views', async ({
  page,
}) => {
  await signInAsTestAdmin(page);

  await expect(page.getByRole('button', { name: 'Accountant View' })).toBeVisible();
  await page.getByRole('button', { name: 'Accountant View' }).click();
  await expect(
    page.getByRole('heading', { name: 'Financial Stewardship' }),
  ).toBeVisible();

  await page.getByRole('button', { name: 'Payroll View' }).click();
  await expect(
    page.getByRole('heading', { name: 'Payroll Management' }),
  ).toBeVisible();

  await page.getByRole('button', { name: 'Tax View' }).click();
  await expect(
    page.getByRole('heading', { name: 'Tax & Compliance Hub' }),
  ).toBeVisible();
});

test('session survives reload and sign out clears the browser session', async ({ page }) => {
  await signInAsTestAdmin(page);
  await page.reload();
  await expect(page.getByText('Active Role:')).toContainText('SUPER_ADMIN');

  await page.getByTitle('Sign out').click();
  await expect(page).toHaveURL(/\/login$/);
  await expect
    .poll(() => page.evaluate(() => localStorage.getItem('auth_token')))
    .toBeNull();
});

test('invalid credentials stay on the login page and show an error', async ({ page }) => {
  await page.goto('/login');
  await page.getByLabel('Email or Username').fill('invalid-test-user');
  await page.getByLabel('Password', { exact: true }).fill('invalid-test-password');
  await page.getByRole('button', { name: 'Sign In' }).click();

  await expect(page).toHaveURL(/\/login$/);
  await expect(
    page.getByText('Invalid credentials. Please try again.'),
  ).toBeVisible();
});
