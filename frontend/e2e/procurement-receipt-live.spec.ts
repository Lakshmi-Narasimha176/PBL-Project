import { expect, test } from '@playwright/test';

const liveEnabled = process.env.SMARTSTOCK_LIVE_E2E === 'true';
const apiUrl = process.env.SMARTSTOCK_API_URL ?? 'http://127.0.0.1:8080';

test('@live persisted recommendation review is read-only and purchase receipt updates stock', async ({ page, request }) => {
  test.setTimeout(120_000);
  test.skip(!liveEnabled, 'Set SMARTSTOCK_LIVE_E2E=true to use isolated live integration services.');

  const suffix = crypto.randomUUID().slice(0, 8);
  const password = 'TestOnly!Pass1234';
  const registration = await request.post(`${apiUrl}/api/v1/auth/register`, {
    data: { shopName: `Browser procurement ${suffix}`, shopLocation: 'Isolated test', ownerName: 'Test owner',
      email: `browser-procurement-${suffix}@example.test`, password, passwordConfirmation: password },
  });
  expect(registration.status()).toBe(201);
  const owner = await registration.json() as { accessToken: string; shopName: string };
  const headers = { Authorization: `Bearer ${owner.accessToken}` };
  const productName = `Browser rice ${suffix}`;
  const created = await request.post(`${apiUrl}/api/v1/products`, { headers, data: {
    name: productName, sku: `BROWSER-${suffix}`, category: 'Test', unit: 'kg',
    purchasePrice: 20, sellingPrice: 30, lowStockThreshold: 5, openingStock: 1,
  } });
  expect(created.ok()).toBeTruthy();
  const product = await created.json() as { id: number; currentStock: number };
  for (const endpoint of ['products', 'suppliers?active=true', 'dashboard?days=30']) {
    const check = await request.get(`${apiUrl}/api/v1/${endpoint}`, { headers });
    expect(check.ok(), `${endpoint} must load for the purchase workspace: ${await check.text()}`).toBeTruthy();
  }

  await page.addInitScript(({ token, shopName }) => {
    sessionStorage.setItem('smartstock.accessToken', token);
    sessionStorage.setItem('smartstock.shopName', shopName);
  }, { token: owner.accessToken, shopName: owner.shopName });
  await page.goto('/ai-insights');
  await expect(page.getByRole('heading', { name: productName })).toBeVisible({ timeout: 45_000 });
  const recommendation = page.locator('.ai-recommendation').filter({ has: page.getByRole('heading', { name: productName }) });
  await expect(recommendation.getByText(/Suggested quantity/i)).toBeVisible();
  const quantityText = await recommendation.locator('dl').innerText();
  const suggested = Number(quantityText.match(/Suggested quantity\s*\n\s*([\d.]+)/i)?.[1]);
  expect(Number.isFinite(suggested) && suggested > 0).toBeTruthy();

  const purchasesBefore = await request.get(`${apiUrl}/api/v1/purchases?page=0&size=100`, { headers });
  expect(purchasesBefore.ok()).toBeTruthy();
  const beforeBody = await purchasesBefore.json() as { content?: unknown[]; totalElements?: number };
  const stockBefore = await request.get(`${apiUrl}/api/v1/products/${product.id}`, { headers });
  expect(stockBefore.ok()).toBeTruthy();
  const beforeProduct = await stockBefore.json() as { currentStock: number };
  expect(beforeProduct.currentStock).toBe(1);

  const purchasesAfterReview = await request.get(`${apiUrl}/api/v1/purchases?page=0&size=100`, { headers });
  const afterBody = await purchasesAfterReview.json() as { content?: unknown[]; totalElements?: number };
  const stockAfterReview = await request.get(`${apiUrl}/api/v1/products/${product.id}`, { headers });
  const afterProduct = await stockAfterReview.json() as { currentStock: number };
  expect(afterBody.totalElements ?? afterBody.content?.length).toBe(beforeBody.totalElements ?? beforeBody.content?.length);
  expect(afterProduct.currentStock).toBe(beforeProduct.currentStock);

  await page.getByRole('link', { name: 'Purchases' }).click();
  await page.getByRole('button', { name: /New purchase/i }).click();
  await expect(page.locator('#purchase-products option')).toHaveCount(1, { timeout: 15_000 });
  const productLabel = await page.locator('#purchase-products option').first().getAttribute('value');
  expect(productLabel).toContain(productName);
  await page.getByLabel('Search products').fill(productLabel ?? '');
  await page.getByRole('button', { name: 'Add product' }).click();
  await expect(page.locator('.purchase-lines tbody tr')).toHaveCount(1);
  await page.locator('.purchase-lines input[aria-label$="quantity"]').fill(String(suggested));
  await page.getByRole('button', { name: 'Save as draft' }).click();
  await expect(page.getByRole('heading', { name: /Purchase #/ })).toBeVisible();
  const purchaseId = Number(new URL(page.url()).pathname.split('/').at(-1));
  expect(Number.isInteger(purchaseId) && purchaseId > 0).toBeTruthy();
  const orderResponse = page.waitForResponse(response => response.url().includes(`/purchases/${purchaseId}/order`) && response.request().method() === 'POST');
  await page.getByRole('button', { name: 'Mark as ordered' }).click();
  const ordered = await orderResponse;
  expect(ordered.ok(), await ordered.text()).toBeTruthy();
  expect((await ordered.json() as { status: string }).status).toBe('ORDERED');
  await page.waitForLoadState('networkidle');
  const receivedQuantityInput = page.locator('form.stack-form input[type="number"]').first();
  await receivedQuantityInput.fill(String(suggested));
  await expect(receivedQuantityInput).toHaveValue(String(suggested));
  const receiptResponse = page.waitForResponse(response => response.url().includes(`/purchases/${purchaseId}/receive`) && response.request().method() === 'POST');
  await page.getByRole('button', { name: 'Confirm received quantities' }).click();
  const received = await receiptResponse;
  expect(received.ok(), await received.text()).toBeTruthy();
  const receipt = await received.json() as { status: string; items: { quantity: number; receivedQuantity: number; remainingQuantity: number }[] };
  expect(received.request().postData(), 'receipt request should send the confirmed quantity').toContain(`"receivedQuantity":${suggested}`);
  expect(receipt.status, JSON.stringify(receipt.items)).toBe('RECEIVED');
  expect(receipt.items[0].receivedQuantity).toBeCloseTo(suggested, 3);

  const finalProduct = await request.get(`${apiUrl}/api/v1/products/${product.id}`, { headers });
  expect(finalProduct.ok()).toBeTruthy();
  const finalStock = await finalProduct.json() as { currentStock: number };
  expect(finalStock.currentStock).toBeCloseTo(1 + suggested, 3);
  await expect(page.getByText(`${suggested} kg`, { exact: true }).first()).toBeVisible();
});
