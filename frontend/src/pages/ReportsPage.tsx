import { useEffect, useMemo, useState } from 'react';
import { getProducts, getReports } from '../api/client';
import type { Product, ReportsData } from '../api/client';

type ExportReport = 'sales-by-day' | 'sales-by-payment' | 'best-sellers'
  | 'purchases-by-day' | 'purchases-by-supplier' | 'profit-and-loss' | 'inventory-valuation';
type CsvReport = { title: string; headers: string[]; rows: string[][] };

const currency = new Intl.NumberFormat(undefined, {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 2,
  maximumFractionDigits: 4,
});
const quantityFormat = new Intl.NumberFormat(undefined, { maximumFractionDigits: 4 });
const numericCsv = /^-?\d+(?:\.\d+)?$/;

function utcDate(daysAgo = 0) {
  const date = new Date();
  date.setUTCDate(date.getUTCDate() - daysAgo);
  return date.toISOString().slice(0, 10);
}

function utcStart(date: string) {
  return new Date(`${date}T00:00:00.000Z`).toISOString();
}

function utcEndExclusive(date: string) {
  const end = new Date(`${date}T00:00:00.000Z`);
  end.setUTCDate(end.getUTCDate() + 1);
  return end.toISOString();
}

function money(value: number) {
  return currency.format(value);
}

function spreadsheetSafe(value: string) {
  const leadingTrimmed = value.trimStart();
  if (!leadingTrimmed || numericCsv.test(leadingTrimmed)) return value;
  return /^[=+\-@\t\r\n]/.test(leadingTrimmed) ? `'${value}` : value;
}

function csvCell(value: string) {
  return `"${spreadsheetSafe(value).replaceAll('"', '""')}"`;
}

export function reportCsv(headers: string[], rows: string[][]) {
  return [headers, ...rows].map((row) => row.map(csvCell).join(',')).join('\r\n') + '\r\n';
}

function downloadCsv(filename: string, report: CsvReport) {
  const blob = new Blob([reportCsv(report.headers, report.rows)], { type: 'text/csv;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  link.click();
  URL.revokeObjectURL(url);
}

function Table({ headers, rows }: Pick<CsvReport, 'headers' | 'rows'>) {
  if (rows.length === 0) return <p className="empty-state">No records in this date range.</p>;
  return (
    <div className="table-scroll">
      <table>
        <thead><tr>{headers.map((header) => <th key={header}>{header}</th>)}</tr></thead>
        <tbody>{rows.map((row, index) => (
          <tr key={`${index}-${row[0]}`}>{row.map((cell, cellIndex) => <td key={`${cellIndex}-${cell}`}>{cell}</td>)}</tr>
        ))}</tbody>
      </table>
    </div>
  );
}

function dailyRows(rows: ReportsData['sales']['byDay']): string[][] {
  return rows.map((row) => [row.date, money(row.amount), String(row.count)]);
}

function inventoryRows(products: Product[]): string[][] {
  return products.filter((product) => product.active).map((product) => [
    product.name,
    product.sku ?? '',
    quantityFormat.format(product.currentStock),
    product.purchasePrice === null ? 'Unavailable' : money(product.purchasePrice),
    product.purchasePrice === null ? 'Unavailable' : money(product.currentStock * product.purchasePrice),
    product.lowStock ? 'Low stock' : 'Available',
  ]);
}

export function ReportsPage() {
  const [from, setFrom] = useState(() => utcDate(29));
  const [to, setTo] = useState(() => utcDate());
  const [reports, setReports] = useState<ReportsData | null>(null);
  const [products, setProducts] = useState<Product[]>([]);
  const [selectedReport, setSelectedReport] = useState<ExportReport>('sales-by-day');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadCount, setReloadCount] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    if (!from || !to || from > to) {
      setReports(null);
      setError('Choose a valid date range.');
      setLoading(false);
      return () => controller.abort();
    }

    setLoading(true);
    setReports(null);
    setError('');
    Promise.all([
      getReports(utcStart(from), utcEndExclusive(to), controller.signal),
      getProducts(controller.signal),
    ]).then(([result, catalog]) => {
      setReports(result);
      setProducts(catalog);
    }).catch((reason: unknown) => {
      if (controller.signal.aborted) return;
      setError(reason instanceof Error ? reason.message : 'Reports could not be loaded.');
    }).finally(() => {
      if (!controller.signal.aborted) setLoading(false);
    });
    return () => controller.abort();
  }, [from, to, reloadCount]);

  const exports = useMemo<Record<ExportReport, CsvReport> | null>(() => {
    if (!reports) return null;
    const salesDay = {
      title: 'Sales by day',
      headers: ['Date (UTC)', 'Billed total (incl. tax)', 'Transactions'],
      rows: dailyRows(reports.sales.byDay),
    };
    const salesPayment = {
      title: 'Sales by payment method',
      headers: ['Payment method', 'Billed total (incl. tax)', 'Transactions'],
      rows: reports.sales.byPaymentMethod.map((row) => [row.method, money(row.amount), String(row.count)]),
    };
    const sellers = {
      title: 'Best-selling products',
      headers: ['Product', 'SKU', 'Quantity', 'Line value before invoice discount/tax'],
      rows: reports.sales.bestSellers.map((row) => [
        row.name, row.sku ?? '', quantityFormat.format(row.quantity), money(row.revenue),
      ]),
    };
    const purchaseDay = {
      title: 'Purchases by day',
      headers: ['Date (UTC)', 'Recorded purchase value', 'Purchases'],
      rows: dailyRows(reports.purchases.byDay),
    };
    const suppliers = {
      title: 'Purchases by supplier',
      headers: ['Supplier', 'Recorded purchase value', 'Purchases'],
      rows: reports.purchases.bySupplier.map((row) => [row.supplier, money(row.amount), String(row.count)]),
    };
    const profit = {
      title: 'Profit and loss',
      headers: ['Product', 'Sales line value before invoice discount/tax', 'Cost of goods sold', 'Gross profit'],
      rows: reports.sales.bestSellers.map((row) => [row.name, money(row.revenue), 'Unavailable', 'Unavailable']),
    };
    const inventory = {
      title: 'Inventory valuation',
      headers: ['Product', 'SKU', 'Available stock', 'Purchase cost / unit', 'Stock valuation', 'Status'],
      rows: inventoryRows(products),
    };
    return {
      'sales-by-day': salesDay,
      'sales-by-payment': salesPayment,
      'best-sellers': sellers,
      'purchases-by-day': purchaseDay,
      'purchases-by-supplier': suppliers,
      'profit-and-loss': profit,
      'inventory-valuation': inventory,
    };
  }, [products, reports]);

  const valuation = products.filter((product) => product.active && product.purchasePrice !== null);
  const valuationTotal = valuation.reduce((sum, product) => sum + product.currentStock * (product.purchasePrice ?? 0), 0);

  return (
    <div className="workspace">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Business performance</p>
          <h1>Reports</h1>
          <p className="intro">Sales, purchasing, profitability, and current inventory from your shop records.</p>
        </div>
      </div>

      <section className="panel" aria-label="Report filters">
        <div className="form-grid">
          <label>From date (UTC)<input type="date" value={from} max={to} onChange={(event) => setFrom(event.target.value)} /></label>
          <label>To date (UTC)<input type="date" value={to} min={from} onChange={(event) => setTo(event.target.value)} /></label>
        </div>
        <div className="form-actions">
          <label className="filter-control">Export report
            <select value={selectedReport} onChange={(event) => setSelectedReport(event.target.value as ExportReport)}>
              <option value="sales-by-day">Sales by day</option>
              <option value="sales-by-payment">Sales by payment method</option>
              <option value="best-sellers">Best-selling products</option>
              <option value="purchases-by-day">Purchases by day</option>
              <option value="purchases-by-supplier">Purchases by supplier</option>
              <option value="profit-and-loss">Profit and loss</option>
              <option value="inventory-valuation">Inventory valuation</option>
            </select>
          </label>
          <button type="button" className="button button-secondary" disabled={loading}
            onClick={() => setReloadCount((count) => count + 1)}>Refresh</button>
          <button type="button" className="button button-primary" disabled={loading || !exports}
            onClick={() => exports && downloadCsv('smartstock-report.csv', exports[selectedReport])}>
            Export current table CSV
          </button>
        </div>
      </section>

      <p className="status-row compact" aria-live="polite">
        {loading ? 'Loading reports…' : reports ? `Showing ${reports.from} to (exclusive) ${reports.to} (UTC).` : ''}
      </p>
      {error && <div className="notice notice-error" role="alert">{error}</div>}
      {loading && <div className="loading-panel" role="status">Loading reports…</div>}
      {reports && exports && (
        <>
          <section aria-label="Report summary" className="metric-grid">
            <Metric label="Billed sales total" value={money(reports.sales.revenue)} hint="Includes tax collected" />
            <Metric label="Transactions" value={String(reports.sales.transactionCount)} />
            <Metric label="Recorded purchase value" value={money(reports.purchases.expenditure)}
              hint={`${reports.purchases.purchaseCount} non-cancelled records; may include unreceived orders`} />
            <Metric label="Inventory at cost" value={money(valuationTotal)}
              hint={valuation.length === products.filter((product) => product.active).length
                ? 'Current stock × recorded purchase cost'
                : 'Partial: some active products have no recorded purchase cost'} />
          </section>

          <section className="panel">
            <div className="section-heading"><h2>Sales report</h2></div>
            <h3>Sales by day</h3>
            <Table {...exports['sales-by-day']} />
            <h3>Sales by payment method</h3>
            <Table {...exports['sales-by-payment']} />
            <h3>Best-selling products</h3>
            <Table {...exports['best-sellers']} />
          </section>

          <section className="panel">
            <div className="section-heading"><h2>Purchase report</h2></div>
            <h3>Purchases by day</h3>
            <Table {...exports['purchases-by-day']} />
            <h3>Purchases by supplier</h3>
            <Table {...exports['purchases-by-supplier']} />
          </section>

          <section className="panel">
            <div className="section-heading"><h2>Profit and loss</h2></div>
            <p className="field-hint">{reports.profitUnavailableReason
              ?? 'Gross and net profit are unavailable because transaction-level cost snapshots and general expenses are not recorded.'}</p>
            <Table {...exports['profit-and-loss']} />
          </section>

          <section className="panel">
            <div className="section-heading"><h2>Inventory valuation</h2></div>
            <p className="field-hint">Current active stock valued at its recorded purchase cost; this is not realized profit.</p>
            <Table {...exports['inventory-valuation']} />
          </section>
        </>
      )}
    </div>
  );
}

function Metric({ label, value, hint }: { label: string; value: string; hint?: string }) {
  return <div className="metric-card"><span>{label}</span><strong>{value}</strong>{hint && <small>{hint}</small>}</div>;
}
