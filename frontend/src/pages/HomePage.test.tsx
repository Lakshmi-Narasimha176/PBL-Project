import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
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
        json: async () => url.includes('/dashboard') ? dashboard : { status: 'ok', service: 'backend' },
      });
    }));

    render(<MemoryRouter><HomePage /></MemoryRouter>);

    expect(await screen.findByText('Active products')).toBeInTheDocument();
    expect(screen.getByText('₹120.00')).toBeInTheDocument();
    expect(screen.getByText('₹180.00')).toBeInTheDocument();
    expect(await screen.findByText('Backend: Connected')).toBeInTheDocument();
    expect(fetch).toHaveBeenCalledWith('/api/v1/dashboard?days=30', expect.any(Object));
    expect(fetch).toHaveBeenCalledWith('/api/v1/health', expect.any(Object));
  });

  it('keeps dashboard data available when the health probe fails', async () => {
    vi.stubGlobal('fetch', vi.fn().mockImplementation((input: RequestInfo | URL) => {
      if (String(input).includes('/health')) return Promise.reject(new Error('Health probe unavailable'));
      return Promise.resolve({ ok: true, json: async () => dashboard });
    }));

    render(<MemoryRouter><HomePage /></MemoryRouter>);

    expect(await screen.findByText('Active products')).toBeInTheDocument();
    expect(await screen.findByText('Backend: Unavailable')).toBeInTheDocument();
    expect(screen.getByText('₹120.00')).toBeInTheDocument();
  });

  it('clears stale metrics when a refresh fails', async () => {
    let dashboardRequests = 0;
    vi.stubGlobal('fetch', vi.fn().mockImplementation((input: RequestInfo | URL) => {
      if (String(input).includes('/health')) {
        return Promise.resolve({ ok: true, json: async () => ({ status: 'ok', service: 'backend' }) });
      }
      dashboardRequests += 1;
      if (dashboardRequests === 1) return Promise.resolve({ ok: true, json: async () => dashboard });
      return Promise.reject(new Error('Dashboard refresh failed'));
    }));

    render(<MemoryRouter><HomePage /></MemoryRouter>);
    expect(await screen.findByText('Active products')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Refresh dashboard' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Dashboard refresh failed');
    expect(screen.queryByText('Active products')).not.toBeInTheDocument();
  });
});
