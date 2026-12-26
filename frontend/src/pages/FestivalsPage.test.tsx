import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { FestivalsPage } from './FestivalsPage';

const isoToday = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(new Date());
const addDays = (iso: string, days: number) => {
  const date = new Date(`${iso}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
};

afterEach(() => { cleanup(); sessionStorage.clear(); vi.restoreAllMocks(); });

describe('FestivalsPage', () => {
  it('associates selected products, shows historical signals, and edits/deletes the event', async () => {
    sessionStorage.setItem('smartstock.accessToken', 'token');
    const product = { id: 7, name: 'Rice', sku: 'RICE', category: 'Grains', unit: 'kg',
      purchasePrice: 10, sellingPrice: 15, lowStockThreshold: 2, active: true, currentStock: 20, lowStock: false };
    let events: Array<Record<string, unknown>> = [];
    const start = addDays(isoToday(), 2);
    const analysis = { eventId: 1, eventName: 'Ugadi', startDate: start, endDate: start,
      historicalOccurrencesUsed: 2, dataSufficiency: 'SUFFICIENT', products: [{ productId: 7,
        productName: 'Rice', normalDailyQuantity: 1, eventDailyQuantity: 2, demandChangePercent: 100,
        direction: 'INCREASE', historicalOccurrencesUsed: 2, confidence: 'low',
        suggestedAdditionalQuantity: 1, explanation: 'Historical same-product comparison.' }] };
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      const method = init?.method ?? 'GET';
      if (url.endsWith('/products')) return { ok: true, status: 200, json: async () => [product] } as Response;
      if (url.endsWith('/analysis')) return { ok: true, status: 200, json: async () => analysis } as Response;
      if (url.endsWith('/festival-events') && method === 'GET') {
        return { ok: true, status: 200, json: async () => events } as Response;
      }
      if (url.endsWith('/festival-events') && method === 'POST') {
        events = [{ ...JSON.parse(String(init?.body)), id: 1 }];
        return { ok: true, status: 201, json: async () => events[0] } as Response;
      }
      if (url.endsWith('/festival-events/1') && method === 'PUT') {
        events = [{ ...JSON.parse(String(init?.body)), id: 1 }];
        return { ok: true, status: 200, json: async () => events[0] } as Response;
      }
      if (url.endsWith('/festival-events/1') && method === 'DELETE') {
        events = [];
        return { ok: true, status: 204, json: async () => null } as Response;
      }
      throw new Error(`Unexpected request: ${method} ${url}`);
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<MemoryRouter><FestivalsPage /></MemoryRouter>);

    fireEvent.change(await screen.findByLabelText('Event name'), { target: { value: 'Ugadi' } });
    fireEvent.change(screen.getByLabelText('Start date'), { target: { value: start } });
    fireEvent.change(screen.getByLabelText('End date'), { target: { value: start } });
    fireEvent.click(screen.getByLabelText('Rice · Grains'));
    fireEvent.click(screen.getByRole('button', { name: 'Add event' }));

    expect(await screen.findByRole('heading', { name: 'Ugadi' })).toBeInTheDocument();
    expect(await screen.findByText('100.0%')).toBeInTheDocument();
    const createCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
    expect(JSON.parse(String(createCall?.[1]?.body))).toMatchObject({ productIds: [7], startDate: start });
    expect(screen.queryByLabelText('Demand multiplier')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Edit' }));
    fireEvent.change(screen.getByLabelText('Event name'), { target: { value: 'Deepavali' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save event' }));
    expect(await screen.findByRole('heading', { name: 'Deepavali' })).toBeInTheDocument();
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'PUT')).toBe(true);

    vi.stubGlobal('confirm', () => true);
    fireEvent.click(screen.getByRole('button', { name: 'Delete' }));
    await waitFor(() => expect(screen.getByText('No festivals in the selected window.')).toBeInTheDocument());
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'DELETE')).toBe(true);
  });

  it('defaults to the next 7 days and renders all three festival recommendation sections', async () => {
    sessionStorage.setItem('smartstock.accessToken', 'token');
    const product = { id: 1, name: 'Cakes', sku: 'CAKE', category: 'Bakery', unit: 'pcs',
      purchasePrice: 120, sellingPrice: 160, lowStockThreshold: 5, active: true, currentStock: 2, lowStock: true };
    const soon = addDays(isoToday(), 6);
    const later = addDays(isoToday(), 25);
    const events = [
      { id: 10, eventName: "New Year's Day", state: null, city: null, startDate: soon, endDate: soon, productIds: [],
        recommendedProducts: [
          { name: 'Cakes', category: 'Bakery', reason: 'Popular New Year celebration item.', inShop: true },
          { name: 'Party Snacks', category: 'Snacks', reason: 'High demand for New Year gatherings.', inShop: false },
        ] },
      { id: 11, eventName: 'Republic Day', state: null, city: null, startDate: later, endDate: later, productIds: [],
        recommendedProducts: [] },
    ];
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith('/products')) return { ok: true, status: 200, json: async () => [product] } as Response;
      if (url.endsWith('/festival-events')) return { ok: true, status: 200, json: async () => events } as Response;
      if (url.endsWith('/analysis')) return { ok: true, status: 200, json: async () => ({ eventId: 10, eventName: "New Year's Day", startDate: soon, endDate: soon, historicalOccurrencesUsed: 0, dataSufficiency: 'INSUFFICIENT_HISTORY', products: [] }) } as Response;
      throw new Error(`Unexpected request: ${url}`);
    }));
    render(<MemoryRouter><FestivalsPage /></MemoryRouter>);

    expect(await screen.findByRole('heading', { name: "New Year's Day" })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Republic Day' })).not.toBeInTheDocument();
    expect(screen.getByText('A. Upcoming festival opportunities')).toBeInTheDocument();
    expect(screen.getByText("B. My shop's stock readiness")).toBeInTheDocument();
    expect(screen.getByText('C. Owner action recommendations')).toBeInTheDocument();
    expect(screen.getByText('Low stock')).toBeInTheDocument();
    expect(screen.getByText('New product opportunity')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Next 12 months' }));
    expect(await screen.findByRole('heading', { name: 'Republic Day' })).toBeInTheDocument();
  });
});
