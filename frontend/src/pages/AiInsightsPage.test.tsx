import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { AiInsightsPage } from './AiInsightsPage';

const isoToday = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(new Date());
const addDays = (iso: string, days: number) => {
  const date = new Date(`${iso}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
};

afterEach(() => { cleanup(); sessionStorage.clear(); vi.restoreAllMocks(); });

describe('AiInsightsPage', () => {
  it('loads real shop AI endpoints and presents supplier, festival, market, and confidence context', async () => {
    sessionStorage.setItem('smartstock.accessToken', 'token');
    const product = { id: 5, name: 'Tomato', sku: 'TOM', category: 'Produce', marketCommodity: 'Tomato', unit: 'kg',
      purchasePrice: 20, sellingPrice: 28, lowStockThreshold: 4, active: true, currentStock: 3, lowStock: true };
    const recommendation = { product_id: 5, recommendation_type: 'replenish', current_stock: 3, forecast_demand: 12,
      suggested_quantity: 9, reason: 'Stock may not cover forecast demand; local market prices are rising.', confidence: 'medium',
      data_sufficiency: 'sufficient', model_or_rule: 'adaptive forecast', expected_cost: 180, stock_coverage_days: 5,
      capi_objective_value: 10, suggested_market: 'KR Market', suggested_supplier_id: 8, suggested_supplier: 'Fresh Farms',
      supplier_quote_price: 20, supplier_lead_time_days: 2, supplier_quote_valid_until: '2026-12-20',
      supplier_reliability_score: 90, supplier_reliability_sample_size: 10, forecast_model: 'weekly_seasonal_naive',
      forecast_validation_wape: 0.073, forecast_validation_bias: -0.02,
      evaluation_metrics: { trailing_7_day_mean_wape: 0.096, trailing_7_day_mean_bias: 0.03,
        weekly_seasonal_naive_wape: 0.073, weekly_seasonal_naive_bias: -0.02,
        linear_regression_time_trend_wape: 0.103, linear_regression_time_trend_bias: 0.01 },
      market_area_fallback: false, market_area_fallback_reason: null };
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input); const method = init?.method ?? 'GET';
      if (url.endsWith('/products')) return { ok: true, status: 200, json: async () => [product] } as Response;
      if (url.endsWith('/shop-profile')) return { ok: true, status: 200, json: async () => ({ ownerId: 1, ownerName: 'Owner',
        emailAddress: 'owner@example.com', shopId: 2, shopName: 'Local Shop', phoneNumber: null, shopCategory: 'Grocery',
        fullAddress: 'Address', city: 'Bengaluru', state: 'Karnataka', pinCode: null, marketArea: 'KR Market', timezone: 'Asia/Kolkata' }) } as Response;
      const festivalStart = addDays(isoToday(), 2);
      const festivalEnd = addDays(isoToday(), 3);
      if (url.endsWith('/festival-events')) return { ok: true, status: 200, json: async () => [{ id: 3, eventName: 'Deepavali', state: 'Karnataka', city: 'Bengaluru', startDate: festivalStart, endDate: festivalEnd, productIds: [5] }] } as Response;
      if (url.includes('/market-prices/product-prices')) return { ok: true, status: 200, json: async () => [] } as Response;
      if (url.endsWith('/ai/inventory-insights')) return { ok: true, status: 200, json: async () => ({ analyzed_at: '2026-12-13T10:00:00Z',
        product_count: 1, low_stock_count: 1, out_of_stock_count: 0, risks: [{ product_id: 5, product_name: 'Tomato', sku: 'TOM',
          unit: 'kg', current_stock: 3, low_stock_threshold: 4, risk_type: 'approaching_threshold', stock_coverage_days: 5,
          forecast_demand: 12, reason: 'Stock coverage is short.', confidence: 'medium', data_sufficiency: 'sufficient',
          predicted_stockout_date: '2026-12-18', movement_status: 'steady', excess_quantity: null, expiry_risk_quantity: 0,
          estimated_wastage_cost: null, expiry_risks: [], actionable_alerts: ['Review replenishment'], capi_risk_cost: null }] }) } as Response;
      if (url.includes('/market-prices?')) return { ok: true, status: 200, json: async () => [{ id: 10, commodity: 'Tomato', marketArea: 'KR Market',
        marketName: 'KR Wholesale', price: 22, unit: 'kg', priceDate: '2026-12-12', source: 'Owner entry',
        sourceTimestamp: '2026-12-12T10:00:00Z', stale: false, changeFromPrevious: 2, changePercent: 10 }] } as Response;
      if (url.endsWith('/ai/procurement-recommendations') && method === 'POST') return { ok: true, status: 200,
        json: async () => ({ analyzed_at: '2026-12-13T10:00:00Z', recommendations: [recommendation] }) } as Response;
      throw new Error(`Unexpected request: ${method} ${url}`);
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<MemoryRouter><AiInsightsPage /></MemoryRouter>);

    expect(await screen.findByText('Stock may not cover forecast demand; local market prices are rising.')).toBeInTheDocument();
    expect(screen.getByText('Suggested supplier').parentElement).toHaveTextContent(/Fresh Farms · ₹20\.00 \/ kg · 2 day lead time/);
    expect(screen.getByText(new RegExp(`Deepavali: ${addDays(isoToday(), 2)} to ${addDays(isoToday(), 3)}`))).toBeInTheDocument();
    const marketHistory = screen.getByText('Observed market history (not a price forecast):').parentElement;
    expect(marketHistory).not.toBeNull();
    expect(marketHistory).toHaveTextContent(/Tomato at KR Wholesale, KR Market: ₹22.00 \/ kg on 2026-12-12/);
    expect(marketHistory).toHaveTextContent('Insufficient valid positive-price observations to calculate a historical change.');
    expect(screen.getByText(/complete-delivery rate: 90.0% across 10 completed orders/)).toBeInTheDocument();
    expect(fetchMock.mock.calls.some(([url]) => String(url).endsWith('/ai/inventory-insights'))).toBe(true);
    fireEvent.click(screen.getByText('Why this model?'));
    expect(screen.getByText('Selected model:').parentElement).toHaveTextContent('Selected model: Weekly seasonal pattern');
    expect(screen.getByText('Data sufficiency:').parentElement).toHaveTextContent('Data sufficiency: sufficient');
    expect(screen.getByText(/7.3% WAPE vs 9.6% and 10.3%/)).toBeInTheDocument();
    expect(screen.getAllByText(/bias -2.0%/)).toHaveLength(2);
    expect(screen.getByText(/lowest WAPE/)).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Forecast horizon (days)'), { target: { value: '14' } });
    fireEvent.change(screen.getByLabelText('Supplier lead time (days)'), { target: { value: '3' } });
    fireEvent.change(screen.getByLabelText('Procurement budget (₹)'), { target: { value: '500' } });
    fireEvent.click(screen.getByRole('button', { name: 'Update recommendations' }));
    await waitFor(() => expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'POST'
      && String(init.body).includes('"availableBudget":500'))).toBe(true));
    const request = fetchMock.mock.calls.filter(([url, init]) => String(url).endsWith('/ai/procurement-recommendations') && init?.method === 'POST').at(-1);
    expect(JSON.parse(String(request?.[1]?.body))).toMatchObject({ leadTimeDays: 3, horizonDays: 14, availableBudget: 500, marketArea: 'KR Market' });

    fireEvent.click(screen.getByRole('button', { name: 'Refresh insights' }));
    await waitFor(() => {
      const refreshed = fetchMock.mock.calls.filter(([url, init]) => String(url).endsWith('/ai/procurement-recommendations')
        && init?.method === 'POST').at(-1);
      expect(JSON.parse(String(refreshed?.[1]?.body))).toMatchObject({
        leadTimeDays: 3, horizonDays: 14, availableBudget: 500, marketArea: 'KR Market',
      });
    });
  });

  it('explains when there is not enough history to compare models', async () => {
    const recommendation = { product_id: 1, recommendation_type: 'replenish', current_stock: 10,
      forecast_demand: 20, suggested_quantity: 10, reason: 'Stock may not cover forecast demand.',
      confidence: 'low', data_sufficiency: 'limited', model_or_rule: 'weekly_seasonal_naive_plus_lead_time',
      expected_cost: null, stock_coverage_days: null, capi_objective_value: null, suggested_market: null,
      market_area_fallback: false, market_area_fallback_reason: null, suggested_supplier_id: null,
      suggested_supplier: null, supplier_quote_price: null, supplier_lead_time_days: null,
      supplier_quote_valid_until: null, supplier_reliability_score: null, supplier_reliability_sample_size: null,
      forecast_model: 'weekly_seasonal_naive', forecast_validation_wape: null, forecast_validation_bias: null };
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith('/products')) return { ok: true, status: 200, json: async () => [] } as Response;
      if (url.endsWith('/shop-profile')) return { ok: true, status: 200, json: async () => ({ marketArea: null, city: null }) } as Response;
      if (url.endsWith('/festival-events')) return { ok: true, status: 200, json: async () => [] } as Response;
      if (url.endsWith('/ai/inventory-insights')) return { ok: true, status: 200, json: async () => ({
        analyzed_at: '2026-12-13T10:00:00Z', product_count: 0, low_stock_count: 0, out_of_stock_count: 0, risks: [],
      }) } as Response;
      if (url.endsWith('/ai/procurement-recommendations')) return { ok: true, status: 200, json: async () => ({
        analyzed_at: '2026-12-13T10:00:00Z', recommendations: [recommendation],
      }) } as Response;
      throw new Error(`Unexpected request: ${url}`);
    }));
    render(<MemoryRouter><AiInsightsPage /></MemoryRouter>);

    fireEvent.click(await screen.findByText('Why this model?'));
    expect(screen.getByText('Selected model:').parentElement).toHaveTextContent('Selected model: Weekly seasonal pattern');
    expect(screen.getByText('Confidence:').parentElement).toHaveTextContent('Confidence: low');
    expect(screen.getByText('Not enough history to compare models')).toBeInTheDocument();
    expect(screen.queryByRole('img', { name: 'Validation WAPE comparison' })).not.toBeInTheDocument();
  });

  it('shows an explicit unavailable state when the AI backend fails', async () => {
    sessionStorage.setItem('smartstock.accessToken', 'token');
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith('/products')) return { ok: true, status: 200, json: async () => [] } as Response;
      if (url.endsWith('/shop-profile')) return { ok: true, status: 200, json: async () => ({ marketArea: null, city: null }) } as Response;
      if (url.endsWith('/festival-events')) return { ok: true, status: 200, json: async () => [] } as Response;
      if (url.includes('/ai/')) return { ok: false, status: 503, json: async () => ({ detail: 'AI service is temporarily unavailable.' }) } as Response;
      throw new Error(`Unexpected request: ${url}`);
    }));
    render(<MemoryRouter><AiInsightsPage /></MemoryRouter>);
    expect(await screen.findAllByText('AI service is temporarily unavailable.')).toHaveLength(2);
  });
});
