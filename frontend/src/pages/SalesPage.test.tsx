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

  it('requests, approves and records settlement for a partial refund using the backend audit APIs', async () => {
    sessionStorage.setItem('smartstock.accessToken', 'token');
    const sale = { id: 7, soldAt: '2026-12-13T10:00:00Z', subtotal: 20, discountAmount: 2, taxRate: 5,
      taxAmount: 0.9, totalAmount: 18.9, paymentMethod: 'CASH', items: [{ saleItemId: 41, productId: 4,
        productName: 'Cooking oil', lineNumber: 1, quantity: 2, unit: 'bottle', unitPrice: 10, lineTotal: 20 }] };
    let returns: Array<Record<string, unknown>> = [];
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input); const method = init?.method ?? 'GET';
      if (url.endsWith('/products')) return { ok: true, status: 200, json: async () => [] } as Response;
      if (url.includes('/sales?page=')) return { ok: true, status: 200, json: async () => ({ content: [sale], totalElements: 1, totalPages: 1, number: 0, size: 20 }) } as Response;
      if (url.endsWith('/sales/7/returns') && method === 'GET') return { ok: true, status: 200, json: async () => returns } as Response;
      if (url.endsWith('/sales/7/returns') && method === 'POST') {
        expect(new Headers(init?.headers).get('Idempotency-Key')).toBeTruthy();
        const body = JSON.parse(String(init?.body)); expect(body.items).toEqual([{ saleItemId: 41, quantity: 1 }]);
        returns = [{ id: 9, saleId: 7, status: 'PENDING', reason: 'Customer return', createdAt: sale.soldAt,
          items: [{ saleItemId: 41, productName: 'Cooking oil', requestedQuantity: 1, approvedQuantity: null,
            subtotalRefunded: null, discountReversed: null, taxReversed: null, refundAmount: null }], refund: null }];
        return { ok: true, status: 201, json: async () => returns[0] } as Response;
      }
      if (url.endsWith('/sales/returns/9/approve')) {
        const body = JSON.parse(String(init?.body)); expect(body.items).toEqual([{ saleItemId: 41, approvedQuantity: 1, restockQuantity: 1, quarantineReason: 'DAMAGED' }]);
        returns = [{ ...returns[0], status: 'APPROVED', items: [{ ...(returns[0].items as Record<string, unknown>[])[0], approvedQuantity: 1, subtotalRefunded: 10, discountReversed: 1, taxReversed: 0.45, refundAmount: 9.45 }], refund: { id: 12, amount: 9.45, paymentMethod: 'CASH', status: 'PENDING', externalReference: null, createdAt: sale.soldAt, settledAt: null } }];
        return { ok: true, status: 200, json: async () => returns[0] } as Response;
      }
      if (url.endsWith('/sales/refunds/12/settle')) {
        const settled = { id: 12, amount: 9.45, paymentMethod: 'CASH', status: 'SETTLED', externalReference: 'UPI-12', createdAt: sale.soldAt, settledAt: sale.soldAt };
        returns = [{ ...returns[0], refund: settled }];
        return { ok: true, status: 200, json: async () => settled } as Response;
      }
      throw new Error(`Unexpected request ${method} ${url}`);
    });
    vi.stubGlobal('fetch', fetchMock); vi.stubGlobal('crypto', { randomUUID: () => 'test-idem-key' });
    vi.stubGlobal('prompt', () => 'UPI-12');
    render(<MemoryRouter><SalesPage /></MemoryRouter>);
    fireEvent.click(await screen.findByRole('button', { name: 'Returns & refunds' }));
    fireEvent.change(await screen.findByLabelText('Sale line'), { target: { value: '41' } });
    fireEvent.change(screen.getByLabelText('Return quantity'), { target: { value: '1' } });
    fireEvent.change(screen.getByLabelText('Reason'), { target: { value: 'Customer return' } });
    fireEvent.click(screen.getByRole('button', { name: 'Request return' }));
    expect(await screen.findByText('Return #9 · PENDING')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Approve return' }));
    expect(await screen.findByText('Return #9 approved. Refund of ₹9.45 is pending settlement.')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Record settlement' }));
    await waitFor(() => expect(screen.getByText(/Refund ₹9.45 · SETTLED/)).toBeInTheDocument());
  });
});
