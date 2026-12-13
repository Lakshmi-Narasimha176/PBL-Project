import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { SalesPage } from './SalesPage';

afterEach(() => { cleanup(); sessionStorage.clear(); vi.restoreAllMocks(); });

describe('SalesPage', () => {
  it('submits a discounted, taxed sale and refreshes the shared sale history and stock', async () => {
    sessionStorage.setItem('smartstock.accessToken', 'token');
    let stock = 10;
    let sales: Array<Record<string, unknown>> = [];
    const product = () => [{ id: 4, name: 'Cooking oil', sku: 'OIL', category: 'Grocery', marketCommodity: null,
      unit: 'bottle', purchasePrice: 80, sellingPrice: 100, lowStockThreshold: 2, active: true, currentStock: stock, lowStock: false }];
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input); const method = init?.method ?? 'GET';
      if (url.endsWith('/products') && method === 'GET') return { ok: true, status: 200, json: async () => product() } as Response;
      if (url.includes('/sales?page=') && method === 'GET') return { ok: true, status: 200,
        json: async () => ({ content: sales, totalElements: sales.length, totalPages: 1, number: 0, size: 20 }) } as Response;
      if (url.endsWith('/sales') && method === 'POST') {
        const body = JSON.parse(String(init?.body));
        stock -= body.items.reduce((sum: number, line: { quantity: number }) => sum + line.quantity, 0);
        const saved = { id: 19, soldAt: '2026-12-13T10:00:00Z', subtotal: 200, discountAmount: 20, taxRate: 5,
          taxAmount: 9, totalAmount: 189, paymentMethod: body.paymentMethod,
          items: [{ productId: 4, productName: 'Cooking oil', lineNumber: 1, quantity: 2, unit: 'bottle', unitPrice: 100, lineTotal: 200 }] };
        sales = [saved];
        return { ok: true, status: 201, json: async () => saved } as Response;
      }
      throw new Error(`Unexpected request: ${method} ${url}`);
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<MemoryRouter><SalesPage /></MemoryRouter>);

    fireEvent.change(await screen.findByLabelText('Product'), { target: { value: '4' } });
    fireEvent.change(screen.getByLabelText('Quantity'), { target: { value: '2' } });
    fireEvent.click(screen.getByRole('button', { name: 'Add to bill' }));
    fireEvent.change(screen.getByLabelText('Bill discount (%)'), { target: { value: '10' } });
    fireEvent.change(screen.getByLabelText('Tax rate (%)'), { target: { value: '5' } });
    expect(screen.getByText('₹189.00')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Complete sale' }));

    expect(await screen.findByText('Sale #19 completed and inventory updated.')).toBeInTheDocument();
    const request = fetchMock.mock.calls.find(([url, init]) => String(url).endsWith('/sales') && init?.method === 'POST');
    expect(JSON.parse(String(request?.[1]?.body))).toMatchObject({
      items: [{ productId: 4, quantity: 2, unitPrice: 100 }], discountAmount: 20, taxRate: 5, paymentMethod: 'CASH',
    });
    await waitFor(() => expect(screen.getByText((_, element) => element?.tagName === 'TD' && element.textContent === '8 bottle')).toBeInTheDocument());
    expect(await screen.findByText('#19')).toBeInTheDocument();
  });
});
