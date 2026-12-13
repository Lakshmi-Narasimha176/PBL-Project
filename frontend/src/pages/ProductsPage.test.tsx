import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { ProductsPage } from './ProductsPage';

afterEach(() => { cleanup(); sessionStorage.clear(); vi.restoreAllMocks(); });

describe('ProductsPage', () => {
  it('creates and edits catalogue products and records stock adjustments', async () => {
    sessionStorage.setItem('smartstock.accessToken', 'token');
    let rows = [{ id: 2, name: 'Rice', sku: 'RICE', category: 'Grains', marketCommodity: null, unit: 'kg',
      purchasePrice: 50, sellingPrice: 60, lowStockThreshold: 3, active: true, currentStock: 8, lowStock: false }];
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input); const method = init?.method ?? 'GET';
      if (url.includes('/adjustments')) return { ok: true, status: 201, json: async () => ({}) } as Response;
      if (url.endsWith('/products') && method === 'GET') return { ok: true, status: 200, json: async () => rows } as Response;
      if (url.endsWith('/products') && method === 'POST') {
        const body = JSON.parse(String(init?.body));
        rows = [...rows, { ...body, id: 3, marketCommodity: null, active: true, currentStock: body.openingStock, lowStock: false }];
        return { ok: true, status: 201, json: async () => rows[1] } as Response;
      }
      if (url.endsWith('/products/2') && method === 'PUT') {
        rows = rows.map(row => row.id === 2 ? { ...row, ...JSON.parse(String(init?.body)) } : row);
        return { ok: true, status: 200, json: async () => rows[0] } as Response;
      }
      throw new Error(`Unexpected request: ${method} ${url}`);
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<MemoryRouter><ProductsPage /></MemoryRouter>);

    await screen.findByText('Rice');
    fireEvent.change(screen.getByLabelText('Product name *'), { target: { value: 'Lentils' } });
    fireEvent.change(screen.getByLabelText('Opening stock *'), { target: { value: '12' } });
    fireEvent.click(screen.getByRole('button', { name: 'Create product' }));
    expect(await screen.findByText('Lentils')).toBeInTheDocument();
    const create = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
    expect(JSON.parse(String(create?.[1]?.body))).toMatchObject({ name: 'Lentils', openingStock: 12, sellingPrice: null });

    fireEvent.click(screen.getAllByRole('button', { name: 'Edit' })[0]);
    fireEvent.change(screen.getByLabelText('Product name *'), { target: { value: 'Basmati rice' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save changes' }));
    expect(await screen.findByText('Basmati rice')).toBeInTheDocument();
    const update = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT');
    expect(JSON.parse(String(update?.[1]?.body))).toMatchObject({ name: 'Basmati rice', purchasePrice: 50, sellingPrice: 60 });

    fireEvent.click(screen.getAllByRole('button', { name: 'Adjust stock' })[0]);
    fireEvent.change(screen.getByLabelText(/Quantity change/), { target: { value: '-2' } });
    fireEvent.change(screen.getByLabelText('Reason *'), { target: { value: 'Damaged goods' } });
    fireEvent.click(screen.getByRole('button', { name: 'Record adjustment' }));
    await waitFor(() => expect(fetchMock.mock.calls.some(([url]) => String(url).includes('/inventory/products/2/adjustments'))).toBe(true));
    const adjustment = fetchMock.mock.calls.find(([url]) => String(url).includes('/adjustments'));
    expect(JSON.parse(String(adjustment?.[1]?.body))).toEqual({ quantityDelta: -2, reason: 'Damaged goods' });
  });
});
