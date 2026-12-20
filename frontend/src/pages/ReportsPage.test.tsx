import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { getProducts, getReports } from '../api/client';
import type { Product, ReportsData } from '../api/client';
import { ReportsPage, reportCsv } from './ReportsPage';
import { localDateEndExclusiveIso, localDateStartIso } from '../utils/localDate';

vi.mock('../api/client', () => ({
  getProducts: vi.fn(),
  getReports: vi.fn(),
}));

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

const products: Product[] = [{
  id: 5,
  name: 'Rice',
  sku: 'R-1',
  category: 'Grocery',
  marketCommodity: null,
  unit: 'kg',
  purchasePrice: 10,
  sellingPrice: 20,
  lowStockThreshold: 2,
  active: true,
  currentStock: 3,
  lowStock: false,
}];

const reports: ReportsData = {
  from: '2026-12-01T00:00:00Z',
  to: '2026-12-12T00:00:00Z',
  sales: {
    revenue: 40,
    transactionCount: 1,
    byDay: [{ date: '2026-12-12', amount: 40, count: 1 }],
    byPaymentMethod: [{ method: 'CASH', amount: 40, count: 1 }],
    bestSellers: [{ productId: 5, name: 'Rice', sku: 'R-1', quantity: 2, revenue: 40 }],
  },
  purchases: {
    expenditure: 0,
    purchaseCount: 0,
    byDay: [],
    bySupplier: [],
  },
  costOfGoodsSoldAvailable: false,
  profitUnavailableReason: 'Sales do not store cost snapshots.',
};

describe('ReportsPage', () => {
  it('loads shop-scoped reports and presents all report categories with honest profit limits', async () => {
    vi.mocked(getReports).mockResolvedValue(reports);
    vi.mocked(getProducts).mockResolvedValue(products);

    render(<MemoryRouter><ReportsPage /></MemoryRouter>);

    expect(await screen.findByText('Sales by day')).toBeInTheDocument();
    expect(screen.getAllByText('Purchases by supplier').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Inventory valuation').length).toBeGreaterThan(0);
    expect(screen.getByText('Sales do not store cost snapshots.')).toBeInTheDocument();
    expect(screen.getAllByText(/₹40\.00/).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/₹30\.00/).length).toBeGreaterThan(0);
    const fromDate = (screen.getByLabelText('From date (local time)') as HTMLInputElement).value;
    const toDate = (screen.getByLabelText('To date (local time)') as HTMLInputElement).value;
    expect(getReports).toHaveBeenCalledWith(
      localDateStartIso(fromDate), localDateEndExclusiveIso(toDate), expect.any(AbortSignal),
    );
    const [from, to] = vi.mocked(getReports).mock.calls[0];
    expect(new Date(to).getTime() - new Date(from).getTime()).toBe(30 * 24 * 60 * 60 * 1000);
  });

  it('exports the selected CSV table from the actual report action', async () => {
    vi.mocked(getReports).mockResolvedValue(reports);
    vi.mocked(getProducts).mockResolvedValue(products);
    const createObjectURL = vi.fn(() => 'blob:report');
    const revokeObjectURL = vi.fn();
    vi.stubGlobal('URL', { createObjectURL, revokeObjectURL });
    const clickedAnchors: HTMLAnchorElement[] = [];
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      clickedAnchors.push(this);
    });

    render(<MemoryRouter><ReportsPage /></MemoryRouter>);
    await screen.findByText('Sales by day');
    fireEvent.change(screen.getByLabelText('Export report'), { target: { value: 'sales-by-payment' } });
    fireEvent.click(screen.getByRole('button', { name: 'Export current table CSV' }));

    expect(createObjectURL).toHaveBeenCalledWith(expect.any(Blob));
    expect(click).toHaveBeenCalledOnce();
    expect(revokeObjectURL).toHaveBeenCalledWith('blob:report');
    expect(clickedAnchors[0].download).toBe('smartstock-report.csv');
  });

  it('escapes CSV cells and neutralizes spreadsheet formulas without changing numeric values', () => {
    expect(reportCsv(['Name', 'Amount'], [
      ['Rice, "Fresh"', '12.3456'],
      ['=HYPERLINK("https://example.test")', '-12.50'],
      ['  @SUM(A1:A2)', '2026-12-12'],
    ])).toBe(
      '"Name","Amount"\r\n'
      + '"Rice, ""Fresh""","12.3456"\r\n'
      + '"\'=HYPERLINK(""https://example.test"")","-12.50"\r\n'
      + '"\'  @SUM(A1:A2)","2026-12-12"\r\n',
    );
  });

  it('does not present stale data when the report API fails', async () => {
    vi.mocked(getReports).mockRejectedValue(new Error('Reports service unavailable.'));
    vi.mocked(getProducts).mockResolvedValue(products);

    render(<MemoryRouter><ReportsPage /></MemoryRouter>);

    expect(await screen.findByRole('alert')).toHaveTextContent('Reports service unavailable.');
    expect(screen.queryByText('Billed sales total')).not.toBeInTheDocument();
  });

  it('shows an invalid-range error and does not call report APIs', async () => {
    vi.mocked(getReports).mockResolvedValue(reports);
    vi.mocked(getProducts).mockResolvedValue(products);

    render(<MemoryRouter><ReportsPage /></MemoryRouter>);
    const from = await screen.findByLabelText('From date (local time)');
    const to = screen.getByLabelText('To date (local time)');
    await screen.findByRole('heading', { name: 'Sales report' });
    const callsBeforeInvalidRange = vi.mocked(getReports).mock.calls.length;
    fireEvent.change(to, { target: { value: '2026-01-01' } });
    fireEvent.change(from, { target: { value: '2026-02-01' } });

    expect(await screen.findByRole('alert')).toHaveTextContent('Choose a valid date range.');
    expect(vi.mocked(getReports)).toHaveBeenCalledTimes(callsBeforeInvalidRange);
  });
});
