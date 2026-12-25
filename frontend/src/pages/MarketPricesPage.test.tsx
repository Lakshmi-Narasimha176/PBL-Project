import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { MarketPricesPage } from './MarketPricesPage';

afterEach(() => {
  cleanup();
  sessionStorage.clear();
  vi.restoreAllMocks();
});

describe('MarketPricesPage', () => {
  it('loads locality history, creates a market price and displays persisted source details', async () => {
    sessionStorage.setItem('smartstock.accessToken', 'market-test-token');
    const rows: Record<string, unknown>[] = [{
      id: 1, commodity: 'Tomato', marketArea: 'Sarjapur', marketName: 'Sarjapur APMC',
      price: 30, unit: 'kg', priceDate: '2026-12-10', source: 'Shop ledger',
      sourceTimestamp: '2026-12-10T08:00:00Z', stale: false, changeFromPrevious: null, changePercent: null,
    }];
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      if (url.includes('/shop-profile')) {
        return { ok: true, status: 200, json: async () => ({ city: 'Bengaluru', marketArea: 'Sarjapur' }) } as Response;
      }
      if (url.includes('/market-prices/locations')) {
        return { ok: true, status: 200, json: async () => [{ marketArea: 'Electronic City', marketName: 'Hosur Road Market', latestPriceDate: '2026-12-11', source: 'AGMARKNET', stale: false, localityMatch: 'SAME_CITY' }] } as Response;
      }
      if (url.includes('/market-prices/providers')) {
        return { ok: true, status: 200, json: async () => [{ provider: 'AGMARKNET', status: 'NOT_CONFIGURED', configured: false, lastAttemptAt: null, lastSuccessAt: null, nextScheduledAttemptAt: null, latestObservationDate: null, lastDiagnostic: 'API key or resource activation required' }] } as Response;
      }
      if (url.includes('/market-prices/product-prices')) {
        return { ok: true, status: 200, json: async () => [
          { productId: 1, productName: 'Tomato', category: 'Vegetables', unit: 'kg', mappedCommodity: 'Tomato',
            status: 'LOCAL_PRICE', localityMatch: 'SAME_CITY', marketName: 'Yeshwanthpur APMC', marketArea: 'Bangalore Urban',
            state: 'Karnataka', priceType: 'WHOLESALE_MANDI', modalPrice: 2400, minPrice: 2000, maxPrice: 2800,
            sourceUnit: 'quintal', currency: 'INR', normalizedModalPrice: 24, normalizedMinPrice: 20, normalizedMaxPrice: 28,
            normalizedUnit: 'kg', observationDate: '2026-12-25', source: 'data.gov.in AGMARKNET',
            sourceTimestamp: '2026-12-25T08:00:00Z', stale: false },
          { productId: 2, productName: 'Bath Soap', category: 'Household', unit: 'pcs', mappedCommodity: null,
            status: 'UNMAPPED', localityMatch: 'UNKNOWN', marketName: null, marketArea: null, state: null,
            priceType: 'WHOLESALE_MANDI', modalPrice: null, minPrice: null, maxPrice: null, sourceUnit: null, currency: null,
            normalizedModalPrice: null, normalizedMinPrice: null, normalizedMaxPrice: null, normalizedUnit: null,
            observationDate: null, source: null, sourceTimestamp: null, stale: false },
        ] } as Response;
      }
      if (url.includes('/products')) return { ok: true, status: 200, json: async () => [] } as Response;
      if (init?.method === 'POST' && url.includes('/market-prices')) {
        const inputPrice = JSON.parse(String(init.body));
        const saved = { ...inputPrice, id: 2, sourceTimestamp: '2026-12-12T08:00:00Z', stale: false,
          changeFromPrevious: 5, changePercent: 16.67 };
        rows.unshift(saved);
        return { ok: true, status: 201, json: async () => saved } as Response;
      }
      return { ok: true, status: 200, json: async () => rows } as Response;
    });
    vi.stubGlobal('fetch', fetchMock);

    render(<MemoryRouter><MarketPricesPage /></MemoryRouter>);
    expect(await screen.findByText('AGMARKNET')).toBeInTheDocument();
    expect(screen.getByText('not configured')).toBeInTheDocument();
    fireEvent.change(await screen.findByLabelText('Commodity'), { target: { value: 'Tomato' } });
    expect(await screen.findByText('Sarjapur APMC')).toBeInTheDocument();
    expect(screen.getByText('Shop ledger')).toBeInTheDocument();
    expect(await screen.findByText('Hosur Road Market')).toBeInTheDocument();
    expect(screen.getByText('same city')).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Comparison location'), { target: { value: 'Electronic City' } });
    await waitFor(() => expect(fetchMock.mock.calls.some(([url]) => String(url).includes('marketArea=Electronic+City'))).toBe(true));
    fireEvent.change(screen.getByLabelText('Comparison location'), { target: { value: 'Sarjapur' } });

    fireEvent.change(screen.getByLabelText('Market name'), { target: { value: 'Sarjapur APMC' } });
    fireEvent.change(screen.getByLabelText('Price'), { target: { value: '35' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save price' }));

    expect(await screen.findByText('Price saved.')).toBeInTheDocument();
    await waitFor(() => expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(true));
    expect(await screen.findByText('35 / kg')).toBeInTheDocument();
    expect(screen.getByText('+16.67%')).toBeInTheDocument();
    const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
    expect(JSON.parse(String(post?.[1]?.body))).toMatchObject({
      commodity: 'Tomato', marketArea: 'Sarjapur', marketName: 'Sarjapur APMC', price: 35, unit: 'kg',
    });
  });
});
