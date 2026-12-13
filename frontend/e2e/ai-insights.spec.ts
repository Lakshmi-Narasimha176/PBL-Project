import { expect, test } from '@playwright/test';

const product = {
  id: 5, name: 'Tomato', sku: 'TOM', category: 'Produce', marketCommodity: 'Tomato', unit: 'kg',
  purchasePrice: 20, sellingPrice: 28, lowStockThreshold: 4, active: true, currentStock: 3, lowStock: true,
};

const recommendation = {
  product_id: 5, recommendation_type: 'replenish', current_stock: 3, forecast_demand: 12,
  suggested_quantity: 9, reason: 'Stock may not cover forecast demand.', confidence: 'medium',
  data_sufficiency: 'sufficient', model_or_rule: 'adaptive forecast', expected_cost: 180,
  stock_coverage_days: 5, capi_objective_value: null, suggested_market: 'KR Wholesale',
  suggested_supplier_id: 8, suggested_supplier: 'Fresh Farms', supplier_quote_price: 20,
  supplier_lead_time_days: 2, supplier_quote_valid_until: '2026-12-20', supplier_reliability_score: null,
  supplier_reliability_sample_size: null, forecast_model: 'trailing_7_day_mean',
  forecast_validation_wape: null, forecast_validation_bias: null,
  market_area_fallback: false, market_area_fallback_reason: null,
};

async function stubShopApis(page: import('@playwright/test').Page, options: { failProcurement?: boolean; marketFallback?: boolean } = {}) {
  const submittedAnalyses: Array<Record<string, unknown>> = [];
  await page.route('**/api/v1/**', async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    const path = url.pathname.replace(/^\/api\/v1/, '');
    const json = (body: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

    if (path === '/dashboard') return json({
      inventory: { totalProducts: 1, totalAvailableStock: 3, purchaseCostInventoryValue: 60, sellingPricePotentialValue: 84,
        lowStockProducts: 1, outOfStockProducts: 0, productsWithoutPurchaseCost: 0, stockByUnit: [{ unit: 'kg', quantity: 3 }] },
      sales: { todaySales: 0, todayTransactions: 0, monthlySales: 0, averageTransactionValue: 0, previousMonthSales: 0 },
      purchases: { todayAmount: 0, monthlyAmount: 0, totalAmount: 0, invoiceCount: 0, pendingReceipts: 0, unpaidInvoices: 0, recentlyReceived: [] },
      lowStock: [], recentTransactions: [], alerts: [],
      summary: { salesInsight: 'No sales.', inventoryInsight: 'Stock recorded.', purchaseInsight: 'No purchases.', bestSellerInsight: 'No ranking.' },
      salesTrend: [], purchaseTrend: [], topSellingProducts: [], inventoryByCategory: [],
    });
    if (path === '/health') return json({ status: 'ok', service: 'backend' });
    if (path === '/festivals') return json([]);
    if (path === '/products') return json([product]);
    if (path === '/shop-profile') return json({ ownerId: 1, ownerName: 'Owner', emailAddress: 'owner@example.test',
      shopId: 2, shopName: 'Test Shop', phoneNumber: null, shopCategory: 'Grocery', fullAddress: 'Test Road',
      city: 'Bengaluru', state: 'Karnataka', pinCode: null, marketArea: 'KR Market', timezone: 'Asia/Kolkata' });
    if (path === '/festival-events') return json([]);
    if (path === '/ai/inventory-insights') return json({ analyzed_at: '2026-12-13T10:00:00Z', product_count: 1,
      low_stock_count: 1, out_of_stock_count: 0, risks: [{ product_id: 5, product_name: 'Tomato', sku: 'TOM', unit: 'kg',
        current_stock: 3, low_stock_threshold: 4, risk_type: 'approaching_threshold', stock_coverage_days: 5,
        forecast_demand: 12, reason: 'Stock is below the threshold.', confidence: 'medium', data_sufficiency: 'sufficient',
        predicted_stockout_date: null, movement_status: 'steady', excess_quantity: null, expiry_risk_quantity: 0,
        estimated_wastage_cost: null, expiry_risks: [], actionable_alerts: [], capi_risk_cost: null }] });
    if (path === '/market-prices') return json([
      { id: 9, commodity: 'Tomato', marketArea: 'KR Market', marketName: 'KR Wholesale', price: 24, unit: 'kg',
        priceDate: '2026-12-12', source: 'Owner entry', sourceTimestamp: '2026-12-12T10:00:00Z', stale: false },
      { id: 8, commodity: 'Tomato', marketArea: 'KR Market', marketName: 'KR Wholesale', price: 20, unit: 'kg',
        priceDate: '2026-12-01', source: 'Owner entry', sourceTimestamp: '2026-12-01T10:00:00Z', stale: false },
    ]);
    if (path === '/ai/procurement-recommendations' && request.method() === 'POST') {
      submittedAnalyses.push(request.postDataJSON() as Record<string, unknown>);
      if (options.failProcurement) return json({ detail: 'Analysis service unavailable.' }, 503);
      const fallbackReason = 'No observation was available for Sarjapur; using the best available shop-recorded locality match Bengaluru.';
      return json({ analyzed_at: '2026-12-13T10:00:00Z', recommendations: [{ ...recommendation,
        market_area_fallback: options.marketFallback ?? false,
        market_area_fallback_reason: options.marketFallback ? fallbackReason : null,
        reason: options.marketFallback ? `${recommendation.reason} ${fallbackReason}` : recommendation.reason,
      }] });
    }
    return json({ message: `Unexpected test API request: ${request.method()} ${path}` }, 404);
  });
  return submittedAnalyses;
}

test.beforeEach(async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.addInitScript(() => {
    sessionStorage.setItem('smartstock.accessToken', 'e2e-owner-token');
    sessionStorage.setItem('smartstock.shopName', 'Test Shop');
  });
});

test('shop owner can navigate from the dashboard and refresh real AI workflow requests on a narrow screen', async ({ page }) => {
  const submittedAnalyses = await stubShopApis(page);
  await page.goto('/');
  await page.getByRole('link', { name: 'Open AI Insights' }).click();
  await expect(page.getByRole('heading', { name: 'AI Insights' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Tomato' })).toBeVisible();
  await expect(page.getByText(/Observed market history \(not a price forecast\)/)).toBeVisible();
  await expect(page.getByText(/Recorded change from 2026-12-01.*\+20\.0%/)).toBeVisible();

  await page.getByLabel('Forecast horizon (days)').fill('14');
  await page.getByLabel('Supplier lead time (days)').fill('3');
  await page.getByLabel('Procurement budget (₹)').fill('500');
  await page.getByRole('button', { name: 'Refresh insights' }).click();
  await expect.poll(() => submittedAnalyses.at(-1)).toMatchObject({
    leadTimeDays: 3, horizonDays: 14, availableBudget: 500, marketArea: 'KR Market',
  });
});

test('AI page reports an API failure instead of showing recommendations as current', async ({ page }) => {
  await stubShopApis(page, { failProcurement: true });
  await page.goto('/ai-insights');
  await expect(page.getByRole('heading', { name: 'AI Insights' })).toBeVisible();
  await expect(page.getByRole('alert').filter({ hasText: 'Analysis service unavailable.' })).toBeVisible();
  await expect(page.getByText('No procurement recommendations returned')).toHaveCount(0);
});

test('shows the reason when market analysis uses another locality', async ({ page }) => {
  await stubShopApis(page, { marketFallback: true });
  await page.goto('/ai-insights');
  await expect(page.getByText(/Market locality fallback: No observation was available for Sarjapur/)).toBeVisible();
});
