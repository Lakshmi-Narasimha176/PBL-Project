import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { AiInsightsPage } from './AiInsightsPage';

afterEach(() => { cleanup(); sessionStorage.clear(); vi.restoreAllMocks(); });

describe('AiInsightsPage', () => {
  it('loads real shop AI endpoints and presents supplier, festival, market, and confidence context', async () => {
    sessionStorage.setItem('smartstock.accessToken', 'token');
    const product = { id: 5, name: 'Tomato', sku: 'TOM', category: 'Produce', marketCommodity: 'Tomato', unit: 'kg',
      purchasePrice: 20, sellingPrice: 28, lowStockThreshold: 4, active: true, currentStock: 3, lowStock: true };
    const recommendation = { product_id: 5, recommendation_type: 'replenish', current_stock: 3, forecast_demand: 12,
      opportunity: { status: 'review', confidence: 'low', reported_regions: ['Karnataka'],
        producing_regions: ['Karnataka'], local_observed_change_percent: null, estimated_transmission_days: null,
        stock_coverage_days: 5, supplier_lead_days: 2,
        evidence: ['PIB (2026-12-12): Karnataka tomato supply disrupted'],
        limitations: ['Recent comparable local observations are insufficient.'] },
      news_signals: [{ headline: 'Karnataka tomato supply disrupted', url: 'https://example.org/tomato',
        source: 'PIB', published_at: '2026-12-12T10:00:00Z', retrieved_at: '2026-12-13T10:00:00Z',
        category: 'supply_disruption', region: 'Karnataka', relevance_score: 0.9, local_match: true }],
      suggested_quantity: 9, reason: 'Stock may not cover forecast demand; local market prices are rising.', confidence: 'medium',
      data_sufficiency: 'sufficient', model_or_rule: 'adaptive forecast', expected_cost: 180, stock_coverage_days: 5,
      capi_objective_value: 10, suggested_market: 'KR Market', suggested_supplier_id: 8, suggested_supplier: 'Fresh Farms',
      supplier_quote_price: 20, supplier_lead_time_days: 2, supplier_quote_valid_until: '2026-12-20',
      supplier_reliability_score: 90, supplier_reliability_sample_size: 10, forecast_model: 'trailing_7_day_mean',
      forecast_validation_wape: 0.2, forecast_validation_bias: 0.05,
      market_area_fallback: false, market_area_fallback_reason: null };
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input); const method = init?.method ?? 'GET';
      if (url.endsWith('/products')) return { ok: true, status: 200, json: async () => [product] } as Response;
      if (url.endsWith('/shop-profile')) return { ok: true, status: 200, json: async () => ({ ownerId: 1, ownerName: 'Owner',
        emailAddress: 'owner@example.com', shopId: 2, shopName: 'Local Shop', phoneNumber: null, shopCategory: 'Grocery',
        fullAddress: 'Address', city: 'Bengaluru', state: 'Karnataka', pinCode: null, marketArea: 'KR Market', timezone: 'Asia/Kolkata' }) } as Response;
      if (url.endsWith('/festival-events')) return { ok: true, status: 200, json: async () => [{ id: 3, eventName: 'Deepavali', state: 'Karnataka', city: 'Bengaluru', startDate: '2026-12-20', endDate: '2026-12-21', productIds: [5] }] } as Response;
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
    expect(screen.getByRole('link', { name: 'Karnataka tomato supply disrupted' })).toHaveAttribute('href', 'https://example.org/tomato');
    const opportunity = screen.getByText('Purchasing opportunity · review · low confidence');
    fireEvent.click(opportunity);
    expect(opportunity.parentElement).toHaveAttribute('open');
    expect(opportunity.parentElement).toHaveTextContent('Review only. The suggested quantity remains based on the existing purchasing calculation.');
    expect(opportunity.parentElement).toHaveTextContent('PIB (2026-12-12): Karnataka tomato supply disrupted');
    expect(opportunity.parentElement).toHaveTextContent('Recent comparable local observations are insufficient.');
    expect(screen.getByText('Suggested supplier').parentElement).toHaveTextContent(/Fresh Farms · ₹20\.00 \/ kg · 2 day lead time/);
    expect(screen.getByText(/Deepavali: 2026-12-20 to 2026-12-21/)).toBeInTheDocument();
    const marketHistory = screen.getByText('Observed market history (not a price forecast):').parentElement;
    expect(marketHistory).not.toBeNull();
    expect(marketHistory).toHaveTextContent(/Tomato at KR Wholesale, KR Market: ₹22.00 \/ kg on 2026-12-12/);
    expect(marketHistory).toHaveTextContent('Insufficient valid positive-price observations to calculate a historical change.');
    expect(screen.getByText(/complete-delivery rate: 90.0% across 10 completed orders/)).toBeInTheDocument();
    expect(fetchMock.mock.calls.some(([url]) => String(url).endsWith('/ai/inventory-insights'))).toBe(true);

    fireEvent.change(screen.getByLabelText('Forecast horizon (days)'), { target: { value: '14' } });
    fireEvent.change(screen.getByLabelText('Supplier lead time (days)'), { target: { value: '3' } });
    fireEvent.change(screen.getByLabelText('Procurement budget (₹)'), { target: { value: '500' } });
    fireEvent.click(screen.getByRole('button', { name: 'Update recommendations' }));
    await waitFor(() => expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'POST'
      && String(init.body).includes('"availableBudget":500'))).toBe(true));
    const request = fetchMock.mock.calls.filter(([url, init]) => String(url).endsWith('/ai/procurement-recommendations') && init?.method === 'POST').at(-1);
    expect(new Headers(request?.[1]?.headers).get('Authorization')).toBe('Bearer token');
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

  it('identifies a forbidden secondary market-history request while procurement succeeds', async () => {
    sessionStorage.setItem('smartstock.accessToken', 'do-not-log-this-token');
    const warning = vi.spyOn(console, 'warn').mockImplementation(() => {});
    const product = { id: 5, name: 'Tomato', sku: 'TOM', marketCommodity: 'Tomato', unit: 'kg' };
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith('/products')) return { ok: true, status: 200, json: async () => [product] } as Response;
      if (url.endsWith('/shop-profile')) return { ok: true, status: 200, json: async () => ({ city: 'Bengaluru' }) } as Response;
      if (url.endsWith('/festival-events')) return { ok: true, status: 200, json: async () => [] } as Response;
      if (url.endsWith('/ai/inventory-insights')) return { ok: true, status: 200, json: async () => ({ risks: [] }) } as Response;
      if (url.includes('/ai/procurement-recommendations')) return { ok: true, status: 200, json: async () => ({ recommendations: [{
        product_id: 5, recommendation_type: 'replenish', current_stock: 1, forecast_demand: 5,
        suggested_quantity: 4, reason: 'Procurement analysis succeeded.', confidence: 'medium',
        data_sufficiency: 'sufficient', model_or_rule: 'threshold',
      }] }) } as Response;
      if (url.includes('/market-prices?')) return { ok: false, status: 403, json: async () => ({ detail: 'Forbidden' }) } as Response;
      throw new Error(`Unexpected request: ${url}`);
    }));

    render(<MemoryRouter><AiInsightsPage /></MemoryRouter>);

    expect(await screen.findByText('Procurement analysis succeeded.')).toBeInTheDocument();
    expect(await screen.findByText('Some product market histories could not be loaded.')).toBeInTheDocument();
    expect(warning).toHaveBeenCalledWith('[SmartStock API] request failed', {
      method: 'GET', path: '/market-prices', status: 403, failureComponent: 'browser-api-response',
    });
    expect(JSON.stringify(warning.mock.calls)).not.toContain('do-not-log-this-token');
  });
});
