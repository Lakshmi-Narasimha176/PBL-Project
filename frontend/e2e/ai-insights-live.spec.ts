import { expect, test } from '@playwright/test';

const liveEnabled = process.env.SMARTSTOCK_LIVE_E2E === 'true';
const apiUrl = process.env.SMARTSTOCK_API_URL ?? 'http://127.0.0.1:8080';

test('@live owner receives live procurement analysis in React', async ({ page, request }) => {
  test.skip(!liveEnabled, 'Set SMARTSTOCK_LIVE_E2E=true to use isolated live integration services.');

  const suffix = crypto.randomUUID().slice(0, 8);
  const email = `react-ai-${suffix}@example.test`;
  const password = 'TestOnly!Pass1234';
  const registration = await request.post(`${apiUrl}/api/v1/auth/register`, {
    data: {
      shopName: `React AI test ${suffix}`,
      shopLocation: 'Isolated AI integration test location',
      ownerName: 'Synthetic React AI owner',
      email,
      password,
      passwordConfirmation: password,
    },
  });
  expect(registration.status()).toBe(201);
  const owner = await registration.json() as { accessToken: string; shopName: string };
  const productName = `React AI rice ${suffix}`;
  const productResponse = await request.post(`${apiUrl}/api/v1/products`, {
    headers: { Authorization: `Bearer ${owner.accessToken}` },
    data: {
      name: productName,
      sku: `REACT-AI-${suffix}`,
      category: 'Test',
      unit: 'kg',
      purchasePrice: 2,
      sellingPrice: 4,
      lowStockThreshold: 5,
      openingStock: 2,
    },
  });
  expect(productResponse.ok()).toBeTruthy();

  await page.addInitScript(({ token, shopName }) => {
    sessionStorage.setItem('smartstock.accessToken', token);
    sessionStorage.setItem('smartstock.shopName', shopName);
  }, { token: owner.accessToken, shopName: owner.shopName });
  await page.goto('/ai-insights');

  await expect(page.getByRole('heading', { name: 'AI Insights' })).toBeVisible();
  await expect(page.getByRole('heading', { name: productName })).toBeVisible({ timeout: 30_000 });
  await expect(page.getByText(/Suggested quantity/i)).toBeVisible();
  await expect(page.getByText(/low confidence/i)).toBeVisible();
});
