import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { getBackendHealth, getDashboard, getFestivalEvents } from '../api/client';
import type { DashboardData, FestivalEvent } from '../api/client';

const currency = new Intl.NumberFormat(undefined, {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 2,
  maximumFractionDigits: 4,
});
const quantityFormat = new Intl.NumberFormat(undefined, { maximumFractionDigits: 2 });

function money(amount: number) {
  return currency.format(amount);
}

function number(amount: number) {
  return quantityFormat.format(amount);
}

function indiaDateToday() {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: 'Asia/Kolkata', year: 'numeric', month: '2-digit', day: '2-digit',
  }).formatToParts(new Date());
  const part = (type: string) => parts.find((value) => value.type === type)?.value ?? '';
  return `${part('year')}-${part('month')}-${part('day')}`;
}

function TrendChart({ title, data }: { title: string; data: DashboardData['salesTrend'] }) {
  const width = 720;
  const height = 190;
  const max = Math.max(1, ...data.map((point) => point.amount));
  const points = data.map((point, index) => {
    const x = data.length <= 1 ? width / 2 : (index / (data.length - 1)) * width;
    const y = height - (point.amount / max) * (height - 28) - 8;
    return `${x},${y}`;
  }).join(' ');
  const peak = data.reduce((best, point) => point.amount > best.amount ? point : best, data[0]);

  return (
    <section className="panel chart-panel">
      <div className="section-heading">
        <div>
          <h2>{title}</h2>
          <p>{data.length ? `Peak ${money(peak.amount)} on ${peak.date}` : 'No activity in this period'}</p>
        </div>
      </div>
      {data.length && data.some((point) => point.amount > 0) ? (
        <div className="chart-scroll">
          <svg className="trend-chart" viewBox={`0 0 ${width} ${height}`} role="img" aria-label={`${title} daily amounts`}>
            <line x1="0" x2={width} y1={height - 1} y2={height - 1} className="chart-axis" />
            <polyline points={points} className="chart-line" />
            {data.map((point, index) => {
              const x = data.length <= 1 ? width / 2 : (index / (data.length - 1)) * width;
              const y = height - (point.amount / max) * (height - 28) - 8;
              return <circle key={point.date} cx={x} cy={y} r="3" className="chart-point">
                <title>{point.date}: {money(point.amount)} ({point.transactions} transactions)</title>
              </circle>;
            })}
          </svg>
          <div className="chart-labels" aria-hidden="true">
            {data.filter((_, index) => index === 0 || index === data.length - 1 || index % Math.ceil(data.length / 5) === 0)
              .map((point) => <span key={point.date}>{point.date.slice(5)}</span>)}
          </div>
        </div>
      ) : <p className="empty-state">No completed transactions are available for this range.</p>}
    </section>
  );
}

function ComparisonChart({ sales, purchases }: {
  sales: DashboardData['salesTrend'];
  purchases: DashboardData['purchaseTrend'];
}) {
  const width = 720;
  const height = 190;
  const max = Math.max(1, ...sales.map((point) => point.amount), ...purchases.map((point) => point.amount));
  const toPoints = (series: DashboardData['salesTrend']) => series.map((point, index) => {
    const x = series.length <= 1 ? width / 2 : (index / (series.length - 1)) * width;
    const y = height - (point.amount / max) * (height - 28) - 8;
    return `${x},${y}`;
  }).join(' ');

  return (
    <section className="panel chart-panel">
      <div className="section-heading"><div><h2>Sales versus purchases</h2><p>Daily recorded totals for the selected range.</p></div></div>
      {sales.some((point) => point.amount > 0) || purchases.some((point) => point.amount > 0) ? (
        <>
          <div className="chart-legend"><span><i className="legend-sales" />Sales</span><span><i className="legend-purchases" />Purchases</span></div>
          <div className="chart-scroll">
            <svg className="trend-chart" viewBox={`0 0 ${width} ${height}`} role="img" aria-label="Sales compared with purchases by day">
              <line x1="0" x2={width} y1={height - 1} y2={height - 1} className="chart-axis" />
              <polyline points={toPoints(sales)} className="chart-line" />
              <polyline points={toPoints(purchases)} className="chart-line chart-line-purchases" />
              {sales.map((point, index) => {
                const x = sales.length <= 1 ? width / 2 : (index / (sales.length - 1)) * width;
                const salesY = height - (point.amount / max) * (height - 28) - 8;
                const purchaseY = height - ((purchases[index]?.amount ?? 0) / max) * (height - 28) - 8;
                return <g key={point.date}>
                  <circle cx={x} cy={salesY} r="2.5" className="chart-point">
                    <title>{point.date} sales: {money(point.amount)}</title>
                  </circle>
                  <circle cx={x} cy={purchaseY} r="2.5" className="chart-point chart-point-purchases">
                    <title>{point.date} purchases: {money(purchases[index]?.amount ?? 0)}</title>
                  </circle>
                </g>;
              })}
            </svg>
          </div>
        </>
      ) : <p className="empty-state">No sales or purchase totals are available for this range.</p>}
    </section>
  );
}

export function HomePage() {
  const [data, setData] = useState<DashboardData | null>(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [days, setDays] = useState(30);
  const [backendStatus, setBackendStatus] = useState('Checking');
  const [selected, setSelected] = useState<DashboardData['recentTransactions'][number] | null>(null);
  const [festivalEvents, setFestivalEvents] = useState<FestivalEvent[]>([]);
  const [festivalError, setFestivalError] = useState('');
  const todayDate = indiaDateToday();
  const upcomingEvents = festivalEvents.filter((event) => event.endDate >= todayDate).slice(0, 4);
  const [reloadCount, setReloadCount] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setData(null);
    setSelected(null);
    setBackendStatus('Checking');
    setError('');
    Promise.all([getDashboard(days, controller.signal), getBackendHealth(controller.signal)])
      .then(([dashboard, health]) => {
        setData(dashboard);
        setBackendStatus(health.status === 'ok' ? 'Connected' : 'Unavailable');
      })
      .catch((reason: unknown) => {
        if (controller.signal.aborted) return;
        setBackendStatus('Unavailable');
        setError(reason instanceof Error ? reason.message : 'Dashboard data could not be loaded.');
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    getFestivalEvents(controller.signal)
      .then((events) => { setFestivalEvents(Array.isArray(events) ? events : []); setFestivalError(''); })
      .catch((reason: unknown) => {
        if (!controller.signal.aborted) setFestivalError(reason instanceof Error ? reason.message : 'Events unavailable.');
      });
    return () => controller.abort();
  }, [days, reloadCount]);

  return (
    <div className="workspace">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Shop overview</p>
          <h1>Dashboard</h1>
          <p className="intro">Current inventory, sales, and purchase activity from your shop records.</p>
        </div>
        <div className="form-actions">
          <Link className="button button-secondary" to="/ai-insights">Open AI Insights</Link>
          <label className="filter-control">
            Chart range
            <select value={days} onChange={(event) => setDays(Number(event.target.value))}>
              <option value={7}>7 days</option>
              <option value={30}>30 days</option>
              <option value={90}>90 days</option>
            </select>
          </label>
          <button type="button" className="button button-secondary" disabled={loading}
            onClick={() => setReloadCount((count) => count + 1)}>
            {loading ? 'Refreshing…' : 'Refresh'}
          </button>
        </div>
      </div>
      <div className="status-row compact" aria-live="polite">
        <span className={`status-dot ${backendStatus === 'Connected' ? 'is-online' : ''}`} />
        <span>Backend: {backendStatus}</span>
      </div>
      {error && <div className="notice notice-error" role="alert">{error}</div>}
      {festivalError && <div className="notice notice-error" role="status">Festival calendar unavailable: {festivalError}</div>}
      <section className="panel">
        <div className="section-heading"><div><h2>Upcoming configured events</h2>
          <p>Dates are owner-entered. Demand recommendations require matching historical sales evidence.</p></div>
          <Link className="text-button" to="/festivals">Manage event calendar</Link></div>
        {upcomingEvents.length === 0
          ? <p className="empty-state">No upcoming events are configured.</p>
          : <ul className="summary-list">{upcomingEvents.map((event) => <li key={event.id}><span>{event.startDate} – {event.endDate}</span>
              <p><strong>{event.eventName ?? event.name}</strong>{[event.city, event.state].filter(Boolean).length
                ? ` · ${[event.city, event.state].filter(Boolean).join(', ')}` : ''}</p></li>)}</ul>}
      </section>
      {loading && !data ? <div className="loading-panel" role="status">Loading shop data…</div> : null}
      {data && (
        <>
          <section aria-labelledby="inventory-title">
            <div className="section-heading"><h2 id="inventory-title">Inventory overview</h2></div>
            <div className="metric-grid">
              <Metric label="Active products" value={number(data.inventory.totalProducts)} />
              <Metric label="Available stock" value={number(data.inventory.totalAvailableStock)}
                hint="Combined quantity; unit breakdown shown below" />
              <Metric label="Purchase-cost valuation" value={money(data.inventory.purchaseCostInventoryValue)}
                hint="Current stock × latest recorded purchase cost" />
              <Metric label="Selling-price potential" value={money(data.inventory.sellingPricePotentialValue)}
                hint="Not realized revenue" />
              <Metric label="Low stock" value={number(data.inventory.lowStockProducts)} />
              <Metric label="Out of stock" value={number(data.inventory.outOfStockProducts)} />
            </div>
            {data.inventory.productsWithoutPurchaseCost > 0 && (
              <p className="field-hint">
                Purchase-cost valuation excludes {data.inventory.productsWithoutPurchaseCost} stocked product(s) without a recorded cost.
              </p>
            )}
          </section>
          <section aria-labelledby="sales-title">
            <div className="section-heading"><h2 id="sales-title">Sales and purchases</h2></div>
            <div className="metric-grid">
              <Metric label="Today's sales" value={money(data.sales.todaySales)} />
              <Metric label="Today's transactions" value={number(data.sales.todayTransactions)} />
              <Metric label="Monthly sales" value={money(data.sales.monthlySales)} />
              <Metric label="Previous month sales" value={money(data.sales.previousMonthSales)} />
              <Metric label="Average transaction" value={money(data.sales.averageTransactionValue)} />
              <Metric label="Today's purchases" value={money(data.purchases.todayAmount)} />
              <Metric label="Monthly purchases" value={money(data.purchases.monthlyAmount)} />
              <Metric label="All-time purchases" value={money(data.purchases.totalAmount)} />
              <Metric label="Purchase invoices" value={number(data.purchases.invoiceCount)} />
              <Metric label="Pending receipts" value={number(data.purchases.pendingReceipts)} />
            </div>
          </section>

          <section className="chart-grid" aria-label="Business trends">
            <TrendChart title="Sales trend" data={data.salesTrend} />
            <TrendChart title="Purchase trend" data={data.purchaseTrend} />
          </section>
          <ComparisonChart sales={data.salesTrend} purchases={data.purchaseTrend} />

          <section className="content-grid">
            <div className="panel" id="low-stock">
              <div className="section-heading">
                <div><h2>Stock to replenish</h2><p>Uses each product's configured minimum threshold.</p></div>
              </div>
              {data.lowStock.length === 0 ? <p className="empty-state">All active products are above their thresholds.</p> : (
                <div className="table-scroll">
                  <table>
                    <thead><tr><th>Product</th><th>Available</th><th>Minimum</th><th>Suggested</th><th>Status</th></tr></thead>
                    <tbody>{data.lowStock.map((item) => (
                      <tr key={item.productId}>
                        <td><strong>{item.name}</strong><small>{item.sku ?? 'No SKU'}</small></td>
                        <td>{number(item.availableQuantity)}</td>
                        <td>{number(item.threshold)}</td>
                        <td>{number(item.suggestedReplenishment)}</td>
                        <td><span className={`badge ${item.outOfStock ? 'badge-danger' : 'badge-warning'}`}>
                          {item.outOfStock ? 'Out of stock' : 'Low stock'}
                        </span></td>
                      </tr>
                    ))}</tbody>
                  </table>
                </div>
              )}
            </div>
            <div className="panel">
              <div className="section-heading"><div><h2>Alerts</h2><p>Actionable issues from current records.</p></div></div>
              {data.alerts.length === 0 ? <p className="empty-state">No current alerts.</p> : (
                <ul className="alert-list">{data.alerts.slice(0, 8).map((alert) => (
                  <li key={alert.id} className={`alert-item severity-${alert.severity.toLowerCase()}`}>
                    <div><strong>{alert.title}</strong><p>{alert.detail}</p></div>
                    {alert.target.startsWith('/purchases')
                      ? <Link to={alert.target}>{alert.action}</Link>
                      : <a href="#low-stock">{alert.action}</a>}
                  </li>
                ))}</ul>
              )}
            </div>
          </section>
          <section className="content-grid">
            <div className="panel">
              <div className="section-heading"><div><h2>Recently received stock</h2><p>Purchases with confirmed receipt activity.</p></div>
                <Link className="text-link" to="/purchases">View purchases</Link>
              </div>
              {data.purchases.recentlyReceived.length === 0 ? <p className="empty-state">No stock receipts recorded yet.</p> : (
                <div className="table-scroll"><table><thead><tr><th>Purchase</th><th>Supplier</th><th>Date</th><th>Amount</th><th>Status</th></tr></thead>
                  <tbody>{data.purchases.recentlyReceived.map((item) => <tr key={item.id}>
                    <td><Link className="table-link" to={`/purchases/${item.id}`}>#{item.id}</Link></td>
                    <td>{item.supplierName ?? 'No supplier'}</td>
                    <td>{new Date(item.purchasedAt).toLocaleDateString()}</td>
                    <td>{money(item.amount)}</td><td><span className="badge">{item.status.replaceAll('_', ' ')}</span></td>
                  </tr>)}</tbody>
                </table></div>
              )}
            </div>
            <div className="panel">
              <div className="section-heading"><div><h2>Available stock by unit</h2><p>Separate quantities are kept separate for unlike units.</p></div></div>
              {data.inventory.stockByUnit.length === 0 ? <p className="empty-state">No active product quantities are available.</p> : (
                <ul className="unit-stock-list">{data.inventory.stockByUnit.map((item) => (
                  <li key={item.unit}><span>{item.unit}</span><strong>{number(item.quantity)}</strong></li>
                ))}</ul>
              )}
            </div>
          </section>
          <section className="content-grid">
            <div className="panel">
              <div className="section-heading"><div><h2>Recent transactions</h2><p>Latest sales and purchase activity.</p></div>
                <Link className="text-link" to="/purchases">Purchase history</Link>
              </div>
              {data.recentTransactions.length === 0 ? <p className="empty-state">No sales or purchases recorded yet.</p> : (
                <div className="table-scroll">
                  <table>
                    <thead><tr><th>Type / ID</th><th>Date</th><th>Items</th><th>Quantity</th><th>Amount</th><th>Status</th></tr></thead>
                    <tbody>{data.recentTransactions.map((transaction) => (
                      <tr key={`${transaction.type}-${transaction.id}`}>
                        <td><button className="table-link" onClick={() => setSelected(transaction)}>
                          {transaction.type === 'SALE' ? 'Sale' : 'Purchase'} #{transaction.id}
                        </button></td>
                        <td>{new Date(transaction.occurredAt).toLocaleString()}</td>
                        <td>{transaction.itemSummary}</td>
                        <td>{number(transaction.quantity)}</td>
                        <td>{money(transaction.amount)}</td>
                        <td><span className="badge">{transaction.status}</span></td>
                      </tr>
                    ))}</tbody>
                  </table>
                </div>
              )}
            </div>
            <div className="panel">
              <div className="section-heading"><div><h2>Business summary</h2><p>Historical data, not a forecast.</p></div></div>
              <ul className="summary-list">
                <li><span>Sales</span><p>{data.summary.salesInsight}</p></li>
                <li><span>Inventory</span><p>{data.summary.inventoryInsight}</p></li>
                <li><span>Purchases</span><p>{data.summary.purchaseInsight}</p></li>
                <li><span>Best seller</span><p>{data.summary.bestSellerInsight}</p></li>
              </ul>
              {data.topSellingProducts.length > 0 && (
                <div className="top-products">
                  <h3>Top sellers this month</h3>
                  {(() => {
                    const maxAmount = Math.max(1, ...data.topSellingProducts.map((item) => item.salesAmount));
                    return data.topSellingProducts.map((item) => (
                      <div className="bar-chart-row" key={item.productId}>
                        <div className="bar-chart-label"><span>{item.name}<small>{number(item.quantitySold)} sold</small></span><strong>{money(item.salesAmount)}</strong></div>
                        <div className="bar-track"><span className="bar-fill" style={{ width: `${Math.max(3, item.salesAmount / maxAmount * 100)}%` }} /></div>
                      </div>
                    ));
                  })()}
                </div>
              )}
              {data.inventoryByCategory.length > 0 && (
                <div className="category-list"><h3>Active products by category</h3>
                  {(() => {
                    const maxQuantity = Math.max(1, ...data.inventoryByCategory.map((item) => item.productCount));
                    return data.inventoryByCategory.map((item) => (
                      <div className="bar-chart-row" key={item.category}>
                        <div className="bar-chart-label"><span>{item.category}</span><strong>{number(item.productCount)} products</strong></div>
                        <div className="bar-track"><span className="bar-fill bar-fill-muted" style={{ width: `${Math.max(3, item.productCount / maxQuantity * 100)}%` }} /></div>
                      </div>
                    ));
                  })()}
                </div>
              )}
            </div>
          </section>
        </>
      )}
      {selected && (
        <div className="modal-backdrop" role="presentation" onClick={() => setSelected(null)}>
          <section className="modal" role="dialog" aria-modal="true" aria-labelledby="transaction-heading"
            onClick={(event) => event.stopPropagation()}>
            <div className="section-heading"><h2 id="transaction-heading">{selected.type} #{selected.id}</h2>
              <button className="icon-button" onClick={() => setSelected(null)} aria-label="Close details">×</button></div>
            <dl className="detail-list">
              <div><dt>Date</dt><dd>{new Date(selected.occurredAt).toLocaleString()}</dd></div>
              <div><dt>Items</dt><dd>{selected.itemSummary}</dd></div>
              <div><dt>Quantity</dt><dd>{number(selected.quantity)}</dd></div>
              <div><dt>Amount</dt><dd>{money(selected.amount)}</dd></div>
              <div><dt>Status</dt><dd>{selected.status}</dd></div>
            </dl>
            {selected.type === 'PURCHASE' && <Link className="button button-primary" to={`/purchases/${selected.id}`}>Open purchase details</Link>}
          </section>
        </div>
      )}
    </div>
  );
}

function Metric({ label, value, hint }: { label: string; value: string; hint?: string }) {
  return <article className="metric-card"><span>{label}</span><strong>{value}</strong>{hint && <small>{hint}</small>}</article>;
}
