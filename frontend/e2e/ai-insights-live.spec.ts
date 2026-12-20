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
  await expect(page.getByText(productName, { exact: true })).toBeVisible({ timeout: 30_000 });
  await expect(page.getByText(/Suggested quantity/i)).toBeVisible();
  await expect(page.getByText(/low confidence/i)).toBeVisible();
});

test('@live React shows persisted festival analysis and market history', async ({ page, request }) => {
  test.skip(!liveEnabled, 'Set SMARTSTOCK_LIVE_E2E=true to use isolated live integration services.');
  const suffix = crypto.randomUUID().slice(0, 8);
  const password = 'TestOnly!Pass1234';
  const registration = await request.post(`${apiUrl}/api/v1/auth/register`, { data: {
    shopName: `React festival market ${suffix}`, shopLocation: 'Isolated UI test locality',
    ownerName: 'Synthetic React owner', email: `react-fi-${suffix}@example.test`,
    password, passwordConfirmation: password,
  } });
  expect(registration.status()).toBe(201);
  const owner = await registration.json() as { accessToken: string; shopName: string };
  const auth = { Authorization: `Bearer ${owner.accessToken}` };
  const productName = `UI tomato ${suffix}`;
  const createdProduct = await request.post(`${apiUrl}/api/v1/products`, { headers: auth, data: {
    name: productName, sku: `UI-TOMATO-${suffix}`, category: 'Produce', unit: 'kg',
    purchasePrice: 12, sellingPrice: 20, lowStockThreshold: 1, openingStock: 0,
  } });
  expect(createdProduct.ok()).toBeTruthy();
  const product = await createdProduct.json() as { id: number };
  const today = new Date();
  today.setDate(today.getDate() + 3);
  const eventDate = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-${String(today.getDate()).padStart(2, '0')}`;
  const eventName = `UI test festival ${suffix}`;
  const eventResponse = await request.post(`${apiUrl}/api/v1/festival-events`, { headers: auth, data: {
    eventName, state: 'Karnataka', city: 'Bengaluru', startDate: eventDate, endDate: eventDate,
    productIds: [product.id],
  } });
  expect(eventResponse.status()).toBe(201);
  const event = await eventResponse.json() as { id: number };
  const priceDate = new Date().toISOString().slice(0, 10);
  const priceResponse = await request.post(`${apiUrl}/api/v1/market-prices`, { headers: auth, data: {
    commodity: 'Tomato', marketArea: 'Bengaluru', marketName: `UI Mandi ${suffix}`,
    price: 32.5, unit: 'kg', priceDate, source: 'Owner entered',
  } });
  expect(priceResponse.status()).toBe(201);

  await page.addInitScript(({ token, shopName }) => {
    sessionStorage.setItem('smartstock.accessToken', token);
    sessionStorage.setItem('smartstock.shopName', shopName);
  }, { token: owner.accessToken, shopName: owner.shopName });
  await page.goto('/festivals');
  await expect(page.getByRole('heading', { name: eventName })).toBeVisible();
  await expect(page.getByText(/Insufficient matching history/i)).toBeVisible();
  await page.goto('/market-prices');
  await page.getByRole('textbox', { name: 'Commodity', exact: true }).fill('Tomato');
  await page.getByLabel('Comparison location').fill('Bengaluru');
  await expect(page.getByRole('heading', { name: 'Market prices' })).toBeVisible();
  await expect(page.getByRole('cell', { name: `UI Mandi ${suffix}`, exact: true })).toBeVisible();
  await expect(page.getByText('32.5 / kg')).toBeVisible();
  await expect(page.getByRole('table').last().getByRole('row').last()).toContainText('Current');

  const otherRegistration = await request.post(`${apiUrl}/api/v1/auth/register`, { data: {
    shopName: `React other shop ${suffix}`, shopLocation: 'Separate isolated locality',
    ownerName: 'Synthetic other owner', email: `react-other-${suffix}@example.test`, password, passwordConfirmation: password,
  } });
  expect(otherRegistration.status()).toBe(201);
  const otherOwner = await otherRegistration.json() as { accessToken: string; shopName: string };
  const otherAuth = { Authorization: `Bearer ${otherOwner.accessToken}` };
  const [otherEvents, otherPrices, foreignAnalysis] = await Promise.all([
    request.get(`${apiUrl}/api/v1/festival-events`, { headers: otherAuth }),
    request.get(`${apiUrl}/api/v1/market-prices?commodity=Tomato&marketArea=Bengaluru`, { headers: otherAuth }),
    request.get(`${apiUrl}/api/v1/festival-events/${event.id}/analysis`, { headers: otherAuth }),
  ]);
  expect(otherEvents.ok()).toBeTruthy();
  expect(await otherEvents.json()).toEqual([]);
  expect(otherPrices.ok()).toBeTruthy();
  expect(await otherPrices.json()).toEqual([]);
  expect(foreignAnalysis.status()).toBe(404);

});
