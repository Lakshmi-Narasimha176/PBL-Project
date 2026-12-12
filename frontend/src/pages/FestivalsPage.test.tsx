import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { FestivalsPage } from './FestivalsPage';

afterEach(() => { cleanup(); vi.restoreAllMocks(); sessionStorage.clear(); });

const event = { id: 5, eventName: 'Ugadi', state: 'Karnataka', city: 'Bengaluru',
  startDate: '2027-04-01', endDate: '2027-04-02', productIds: [7] };
const product = { id: 7, name: 'Rice', sku: 'R-1', category: 'Grains', unit: 'kg', purchasePrice: 10,
  sellingPrice: 15, lowStockThreshold: 2, active: true, currentStock: 4, lowStock: false };

describe('FestivalsPage', () => {
  it('loads real shop data and saves an explicitly dated event', async () => {
    sessionStorage.setItem('smartstock.accessToken', 'test-token');
    const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      if (url.endsWith('/festival-events') && init?.method === 'POST') {
        return Promise.resolve({ ok: true, status: 201, json: async () => event });
      }
      if (url.endsWith('/festival-events')) return Promise.resolve({ ok: true, json: async () => [] });
      if (url.endsWith('/products')) return Promise.resolve({ ok: true, json: async () => [product] });
      throw new Error(`Unexpected request: ${url}`);
    });
    vi.stubGlobal('fetch', fetchMock);

    render(<FestivalsPage />);
    fireEvent.change(await screen.findByLabelText('Event name'), { target: { value: 'Ugadi' } });
    fireEvent.change(screen.getByLabelText('Start date'), { target: { value: '2027-04-01' } });
    fireEvent.change(screen.getByLabelText('End date'), { target: { value: '2027-04-02' } });
    fireEvent.click(screen.getByLabelText('Rice · R-1'));
    fireEvent.click(screen.getByRole('button', { name: 'Save event' }));

    expect(await screen.findByRole('status')).toHaveTextContent('Event saved.');
    const post = fetchMock.mock.calls.find(([url, init]) => String(url).endsWith('/festival-events') && init?.method === 'POST');
    expect(JSON.parse(String(post?.[1]?.body))).toMatchObject({ eventName: 'Ugadi', startDate: '2027-04-01', productIds: [7] });
  });

  it('shows missing evidence instead of a forecast when history is insufficient', async () => {
    vi.stubGlobal('fetch', vi.fn().mockImplementation((input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith('/festival-events')) return Promise.resolve({ ok: true, json: async () => [event] });
      if (url.endsWith('/products')) return Promise.resolve({ ok: true, json: async () => [product] });
      if (url.endsWith('/festival-events/5/analysis')) return Promise.resolve({ ok: true, json: async () => ({
        eventId: 5, eventName: 'Ugadi', startDate: event.startDate, endDate: event.endDate,
        historicalOccurrencesUsed: 0, dataSufficiency: 'INSUFFICIENT_HISTORY',
        products: [{ productId: 7, productName: 'Rice', normalDailyQuantity: null, eventDailyQuantity: null,
          demandChangePercent: null, direction: 'INSUFFICIENT_HISTORY', historicalOccurrencesUsed: 0, confidence: 'low',
          suggestedAdditionalQuantity: null, explanation: 'Need more historical occurrences.' }],
      }) });
      throw new Error(`Unexpected request: ${url}`);
    }));

    render(<FestivalsPage />);
    fireEvent.click(await screen.findByRole('button', { name: 'Analyze' }));
    expect(await screen.findByText(/Insufficient historical evidence/)).toBeInTheDocument();
    expect(screen.getByText('insufficient history')).toBeInTheDocument();
    expect(screen.getByText(/Need more historical occurrences/)).toBeInTheDocument();
  });
});
