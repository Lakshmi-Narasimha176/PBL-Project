import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { HomePage } from './HomePage';

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

const dashboard = {
  inventory: {
    totalProducts: 4,
    totalAvailableStock: 22,
    purchaseCostInventoryValue: 120,
    sellingPricePotentialValue: 180,
    lowStockProducts: 1,
    outOfStockProducts: 0,
    productsWithoutPurchaseCost: 0,
    stockByUnit: [{ unit: 'each', quantity: 22 }],
  },
  sales: { todaySales: 25, todayTransactions: 2, monthlySales: 200, averageTransactionValue: 12.5, previousMonthSales: 150 },
  purchases: { todayAmount: 10, monthlyAmount: 50, totalAmount: 500, invoiceCount: 3, pendingReceipts: 1, unpaidInvoices: 1, recentlyReceived: [] },
  lowStock: [],
  recentTransactions: [],
  alerts: [],
  summary: {
    salesInsight: 'Two transactions recorded.',
    inventoryInsight: 'Cost is based on recorded product cost.',
    purchaseInsight: 'One receipt pending.',
    bestSellerInsight: 'No ranking yet.',
  },
  salesTrend: [{ date: '2026-12-05', amount: 25, transactions: 2 }],
  purchaseTrend: [{ date: '2026-12-05', amount: 10, transactions: 1 }],
  topSellingProducts: [],
  inventoryByCategory: [],
};

describe('HomePage', () => {
  it('loads shop-scoped dashboard data from the backend', async () => {
    vi.stubGlobal('fetch', vi.fn().mockImplementation((input: RequestInfo | URL) => {
      const url = String(input);
      return Promise.resolve({
        ok: true,
        json: async () => url.includes('/dashboard') ? dashboard
          : url.includes('/festival-events') ? [] : { status: 'ok', service: 'backend' },
      });
    }));

    render(<MemoryRouter><HomePage /></MemoryRouter>);

    expect(await screen.findByText('Active products')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Open AI Insights' })).toHaveAttribute('href', '/ai-insights');
    expect(screen.getByText('₹120.00')).toBeInTheDocument();
    expect(screen.getByText('₹180.00')).toBeInTheDocument();
    expect(await screen.findByText('Backend: Connected')).toBeInTheDocument();
    expect(fetch).toHaveBeenCalledWith('/api/v1/dashboard?days=30', expect.any(Object));
    expect(fetch).toHaveBeenCalledWith('/api/v1/health', expect.any(Object));
    expect(fetch).toHaveBeenCalledWith('/api/v1/festivals', expect.any(Object));
  });

  it('reloads for the selected range and does not leave old data presented as current', async () => {
    const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL) => Promise.resolve({
      ok: true,
      json: async () => String(input).includes('/dashboard') ? dashboard : { status: 'ok', service: 'backend' },
    }));
    vi.stubGlobal('fetch', fetchMock);
    render(<MemoryRouter><HomePage /></MemoryRouter>);
    expect(await screen.findByText('Active products')).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Chart range'), { target: { value: '7' } });
    expect(await screen.findByText('Active products')).toBeInTheDocument();
    await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/v1/dashboard?days=7', expect.any(Object)));

    fireEvent.click(screen.getByRole('button', { name: 'Refresh' }));
    await waitFor(() => expect(fetchMock.mock.calls.filter(([url]) => String(url).includes('/dashboard'))).toHaveLength(3));
  });
});
