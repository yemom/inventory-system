import { expect, test } from '@playwright/test';
import { signInAsTestAdmin } from './fixtures/auth';

test('floating chatbot icon appears on public and authenticated pages and opens by role', async ({
  page,
}) => {
  test.setTimeout(120_000);

  // 1. Public / signed-out page -> opens Customer Support chatbot
  await page.goto('/login');
  const launcher = page.getByTestId('chatbot-launcher');
  await expect(launcher).toBeVisible();
  await expect(launcher).toHaveAttribute('data-chatbot-mode', 'customer');

  await launcher.click();
  const supportDialog = page.getByRole('dialog', { name: 'StockFlow Support' });
  await expect(supportDialog).toBeVisible();
  await expect(page.getByLabel('Email address')).toBeVisible();
  await supportDialog.getByRole('button', { name: 'Close chatbot' }).click();
  await expect(page.getByRole('dialog')).toBeHidden();

  // 2. Signed in as SUPER_ADMIN -> icon remains on dashboard & sub-pages and opens Admin AI Assistant
  await signInAsTestAdmin(page);
  await expect(launcher).toBeVisible();
  await expect(launcher).toHaveAttribute('data-chatbot-role', 'SUPER_ADMIN');
  await expect(launcher).toHaveAttribute('data-chatbot-mode', 'staff');

  await page.goto('/products');
  await expect(launcher).toBeVisible();

  await launcher.click();
  await expect(
    page.getByRole('dialog', { name: 'Admin AI Assistant' }),
  ).toBeVisible();

  const askPromise = page.waitForResponse(
    (response) =>
      response.url().endsWith('/api/v1/chatbot/ask') &&
      response.request().method() === 'POST',
  );
  await page
    .getByRole('button', { name: 'What was our net profit this month?' })
    .click();
  const askResponse = await askPromise;
  expect(askResponse.ok()).toBeTruthy();

  await expect(
    page.getByRole('dialog', { name: 'Admin AI Assistant' }),
  ).toContainText(/profit|no/i);
});
