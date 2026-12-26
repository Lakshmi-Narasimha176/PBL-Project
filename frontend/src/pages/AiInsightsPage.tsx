import { useCallback, useEffect, useMemo, useState } from 'react';
import { getAiInventoryInsights, getAiProcurementInsights, getMarketPrices, getProductFestivalEvents, getProducts, getProductWiseMarketPrices, getShopProfile } from '../api/client';
import type { AiInventoryInsights, AiProcurementInsights, ProductFestivalEvent, MarketPrice, Product, ProductMarketPrice, ShopProfile } from '../api/client';

const money = (value: number | null | undefined) => value == null ? '—' : `₹${value.toFixed(2)}`;
const quantity = (value: number | null | undefined, unit: string) => value == null ? '—' : `${Number(value.toFixed(2))} ${unit}`;
const today = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(new Date());
const addDays = (isoDate: string, days: number) => {
  const date = new Date(`${isoDate}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
};
const forecastModels = [
  { key: 'trailing_7_day_mean', label: 'Trailing 7-day average' },
  { key: 'weekly_seasonal_naive', label: 'Weekly seasonal pattern' },
  { key: 'linear_regression_time_trend', label: 'Linear trend' },
] as const;

const modelLabel = (model: string | null | undefined) => {
  const key = model?.replace('_plus_lead_time', '');
  return forecastModels.find(candidate => candidate.key === key)?.label
    ?? (key ?? 'Unknown model').replaceAll('_', ' ');
};

export function AiInsightsPage() {
  const [products, setProducts] = useState<Product[]>([]);
  const [profile, setProfile] = useState<ShopProfile | null>(null);
  const [events, setEvents] = useState<ProductFestivalEvent[]>([]);
  const [marketPrices, setMarketPrices] = useState<Record<number, MarketPrice[]>>({});
  const [shopMarketPrices, setShopMarketPrices] = useState<ProductMarketPrice[]>([]);
  const [inventory, setInventory] = useState<AiInventoryInsights | null>(null);
  const [procurement, setProcurement] = useState<AiProcurementInsights | null>(null);
  const [horizon, setHorizon] = useState('30');
  const [leadTime, setLeadTime] = useState('7');
  const [budget, setBudget] = useState('');
  const [loading, setLoading] = useState(true);
  const [procurementLoading, setProcurementLoading] = useState(false);
  const [inventoryError, setInventoryError] = useState('');
  const [procurementError, setProcurementError] = useState('');
  const [contextError, setContextError] = useState('');

  const refresh = useCallback(async (signal?: AbortSignal, analysis = { leadTimeDays: 7, horizonDays: 30, availableBudget: null as number | null }) => {
    setLoading(true); setInventoryError(''); setProcurementError(''); setContextError('');
    const [productResult, profileResult, eventResult, inventoryResult, shopPriceResult] = await Promise.allSettled([
      getProducts(signal), getShopProfile(signal), getProductFestivalEvents(signal), getAiInventoryInsights(signal),
      getProductWiseMarketPrices(undefined, signal),
    ]);
    if (signal?.aborted) return;
    if (shopPriceResult.status === 'fulfilled') setShopMarketPrices(shopPriceResult.value);
    const catalogue = productResult.status === 'fulfilled' ? productResult.value : [];
    const shop = profileResult.status === 'fulfilled' ? profileResult.value : null;
    if (productResult.status === 'fulfilled') setProducts(catalogue);
    if (profileResult.status === 'fulfilled') setProfile(shop);
    else setContextError('Shop locality could not be loaded. Recommendations will use available shop records without a locality preference.');
    if (eventResult.status === 'fulfilled') setEvents(eventResult.value);
    else setContextError('Festival context could not be loaded. Procurement analysis may omit upcoming events.');
    if (inventoryResult.status === 'fulfilled') setInventory(inventoryResult.value);
    else setInventoryError(inventoryResult.reason instanceof Error ? inventoryResult.reason.message : 'Inventory insights are unavailable.');
    if (productResult.status === 'rejected') setContextError('Product catalogue could not be loaded. Product names may be unavailable.');
    setLoading(false);

    const [procurementResult, ...priceResults] = await Promise.allSettled([
      getAiProcurementInsights({ ...analysis, marketArea: shop?.marketArea || shop?.city || null }, signal),
      ...catalogue.filter(item => item.marketCommodity && (shop?.marketArea || shop?.city))
        .map(item => getMarketPrices(item.marketCommodity!, shop!.marketArea || shop!.city!,
          new Date(Date.now() - 90 * 86400000).toISOString().slice(0, 10), today(), signal)
          .then(rows => ({ productId: item.id, rows }))),
    ]);
    if (signal?.aborted) return;
    if (procurementResult.status === 'fulfilled') setProcurement(procurementResult.value);
    else setProcurementError(procurementResult.reason instanceof Error ? procurementResult.reason.message : 'Procurement recommendations are unavailable.');
    const prices: Record<number, MarketPrice[]> = {};
    priceResults.forEach(result => { if (result.status === 'fulfilled') prices[result.value.productId] = result.value.rows; });
    setMarketPrices(prices);
    if (priceResults.some(result => result.status === 'rejected')) setContextError(current => current || 'Some product market histories could not be loaded.');
  }, []);

  useEffect(() => { const controller = new AbortController(); void refresh(controller.signal); return () => controller.abort(); }, [refresh]);

  async function runProcurement() {
    setProcurementLoading(true); setProcurementError('');
    try {
      setProcurement(await getAiProcurementInsights({ leadTimeDays: Number(leadTime), horizonDays: Number(horizon),
        availableBudget: budget.trim() ? Number(budget) : null, marketArea: profile?.marketArea || profile?.city || null }));
    } catch (cause) { setProcurementError(cause instanceof Error ? cause.message : 'Procurement recommendations are unavailable.'); }
    finally { setProcurementLoading(false); }
  }

  const productById = useMemo(() => new Map(products.map(product => [product.id, product])), [products]);
  const relevantEvents = (productId: number) => events.filter(event => event.productIds?.includes(productId)
    && event.endDate >= today()).sort((a, b) => a.startDate.localeCompare(b.startDate));
  const upcomingByDays = useMemo(() => {
    const start = today();
    const cutoff = addDays(start, 7);
    return events
      .filter(event => event.endDate >= start && event.startDate <= cutoff)
      .sort((a, b) => a.startDate.localeCompare(b.startDate));
  }, [events]);

  return <div className="workspace">
    <div className="page-heading"><div><p className="eyebrow">Decision support</p><h1>AI Insights</h1>
      <p className="intro">Shop-scoped inventory risks and procurement recommendations from the SmartStock analysis services.</p></div>
      <button className="button button-secondary" type="button" onClick={() => void refresh(undefined, {
        leadTimeDays: Number(leadTime), horizonDays: Number(horizon), availableBudget: budget.trim() ? Number(budget) : null,
      })} disabled={loading}>Refresh insights</button></div>
    {contextError && <div className="notice notice-info" role="status">{contextError}</div>}
    {profile && !(profile.marketArea || profile.city)
      && <div className="notice notice-info" role="status">No shop locality is configured. Locality-specific market observations cannot be loaded; recommendations fall back to the inventory, sales, purchase, supplier and festival records available to the backend.</div>}

    <section className="panel"><div className="section-heading"><div><h2>Procurement recommendations</h2>
      <p>Recommendations use shop sales, stock, open purchases, supplier quotes, available market records, expiry exposure, and linked festival history where available.</p></div></div>
      <div className="form-grid ai-controls">
        <label>Forecast horizon (days)<input type="number" min="1" max="365" value={horizon} onChange={event => setHorizon(event.target.value)} /></label>
        <label>Supplier lead time (days)<input type="number" min="1" max="365" value={leadTime} onChange={event => setLeadTime(event.target.value)} /></label>
        <label>Procurement budget (₹)<input type="number" min="0" step="0.01" value={budget} onChange={event => setBudget(event.target.value)} placeholder="No budget limit" /></label>
        <div><span className="field-hint">Shop locality: {profile?.marketArea || profile?.city || 'Not configured'}</span></div>
        <div className="field-wide"><button className="button button-primary" type="button" disabled={procurementLoading || loading}
          onClick={() => void runProcurement()}>{procurementLoading ? 'Analyzing…' : 'Update recommendations'}</button></div>
      </div>
      {procurementError && <div className="notice notice-error" role="alert">{procurementError}</div>}
      {loading && !procurement ? <div className="loading-panel">Loading procurement analysis…</div> : procurement?.recommendations.length ?
        <div className="ai-recommendation-list">{procurement.recommendations.map((item, index) => {
          const product = productById.get(item.product_id);
          const linkedEvents = relevantEvents(item.product_id);
          const prices = marketPrices[item.product_id] ?? [];
          const datedPrices = [...prices].sort((a, b) => a.priceDate.localeCompare(b.priceDate));
          const latestPrice = datedPrices.at(-1);
          const earliestPrice = datedPrices[0];
          const observedChange = earliestPrice && latestPrice && earliestPrice.id !== latestPrice.id
            && earliestPrice.price > 0
            ? ((latestPrice.price - earliestPrice.price) / earliestPrice.price) * 100 : null;
          const selectedModel = item.forecast_model ?? item.model_or_rule;
          const modelScores = forecastModels.map(model => ({
            ...model,
            wape: item.evaluation_metrics?.[`${model.key}_wape`],
            bias: item.evaluation_metrics?.[`${model.key}_bias`],
          }));
          const hasModelScores = modelScores.every(model => typeof model.wape === 'number' && Number.isFinite(model.wape));
          const bestWape = hasModelScores ? Math.min(...modelScores.map(model => model.wape!)) : null;
          const selectedScore = modelScores.find(model => model.key === selectedModel?.replace('_plus_lead_time', ''));
          const selectedIsBest = hasModelScores && selectedScore?.wape === bestWape;
          const comparisonSentence = hasModelScores && selectedScore?.wape != null
            ? selectedIsBest
              ? `Chosen because it had the lowest validation error (${(selectedScore.wape * 100).toFixed(1)}% WAPE vs ${modelScores.filter(model => model.key !== selectedScore.key).map(model => `${(model.wape! * 100).toFixed(1)}%`).join(' and ')}).`
              : `Selected using validation WAPE and bias: ${modelLabel(selectedModel)} had ${(selectedScore.wape * 100).toFixed(1)}% WAPE; ${modelScores.find(model => model.wape === bestWape)?.label} had the lowest WAPE at ${(bestWape! * 100).toFixed(1)}%.`
            : 'Not enough history to compare models';
          return <article className="ai-recommendation" key={`${item.product_id}-${index}`}>
            <div className="section-heading"><div><p className="eyebrow">{item.recommendation_type.replaceAll('_', ' ')}</p>
              <h3>{product?.name ?? `Product #${item.product_id}`}</h3></div><span className={`confidence confidence-${item.confidence.toLowerCase()}`}>{item.confidence} confidence</span></div>
            <p>{item.reason}</p>
            <dl className="detail-list">
              <div><dt>Suggested quantity</dt><dd>{quantity(item.suggested_quantity, product?.unit ?? '')}</dd></div>
              <div><dt>Current stock</dt><dd>{quantity(item.current_stock, product?.unit ?? '')}</dd></div>
              <div><dt>Forecast demand</dt><dd>{quantity(item.forecast_demand, product?.unit ?? '')} · {item.forecast_model ?? item.model_or_rule}</dd></div>
              <div><dt>Expected purchase cost</dt><dd>{money(item.expected_cost)}</dd></div>
              <div><dt>Suggested supplier</dt><dd>{item.suggested_supplier ?? 'No supplier quote selected'}{item.supplier_quote_price != null && ` · ${money(item.supplier_quote_price)} / ${product?.unit ?? 'unit'}`}{item.supplier_lead_time_days != null && ` · ${item.supplier_lead_time_days} day lead time`}</dd></div>
              <div><dt>Alternative market</dt><dd>{item.suggested_market ?? 'No market alternative selected'}</dd></div>
              <div><dt>Forecast validation</dt><dd>{item.forecast_validation_wape == null ? 'Insufficient validation data' : `WAPE ${(item.forecast_validation_wape * 100).toFixed(1)}%`}{item.forecast_validation_bias != null && ` · signed bias ${(item.forecast_validation_bias * 100).toFixed(1)}%`}</dd></div>
              <div><dt>Data sufficiency</dt><dd>{item.data_sufficiency}</dd></div>
            </dl>
            {item.supplier_reliability_score != null && <p className="field-hint">Supplier complete-delivery rate: {item.supplier_reliability_score.toFixed(1)}% across {item.supplier_reliability_sample_size ?? '—'} completed orders. This is not an on-time delivery measure.</p>}
            <details className="ai-model-explanation">
              <summary>Why this model?</summary>
              <p><strong>Selected model:</strong> {modelLabel(selectedModel)}</p>
              <p><strong>Confidence:</strong> {item.confidence}</p>
              {hasModelScores ? <>
                <p><strong>Data sufficiency:</strong> {item.data_sufficiency}</p>
                <div className="ai-model-chart" role="img" aria-label="Validation WAPE comparison">
                  {modelScores.map(model => {
                    const isBest = model.wape === bestWape;
                    const isSelected = model.key === selectedModel?.replace('_plus_lead_time', '');
                    const barWidth = bestWape === 0 ? 100 : Math.max((model.wape! / Math.max(...modelScores.map(candidate => candidate.wape!)) * 100), 2);
                    return <div className="ai-model-row" key={model.key}>
                      <div className="ai-model-label">
                        <span>{model.label}{isSelected ? ' · selected' : ''}{isBest ? ' · lowest WAPE' : ''}</span>
                        <span>{(model.wape! * 100).toFixed(1)}% WAPE{typeof model.bias === 'number' ? ` · bias ${(model.bias * 100).toFixed(1)}%` : ''}</span>
                      </div>
                      <div className="ai-model-track"><span className={isBest ? 'ai-model-bar ai-model-bar-best' : 'ai-model-bar'} style={{ width: `${barWidth}%` }} /></div>
                    </div>;
                  })}
                </div>
                <p className="ai-model-explanation-text">{comparisonSentence}</p>
              </> : <p className="ai-model-explanation-text">{comparisonSentence}</p>}
            </details>
            {linkedEvents.length > 0 && <div className="ai-context"><strong>Linked festival context</strong><ul>{linkedEvents.map(event => <li key={event.id}>{event.eventName}: {event.startDate} to {event.endDate}</li>)}</ul></div>}
            {item.market_area_fallback && item.market_area_fallback_reason
              && <p className="ai-context"><strong>Market locality fallback:</strong> {item.market_area_fallback_reason}</p>}
            {latestPrice && <p className="ai-context"><strong>Observed market history (not a price forecast):</strong> {latestPrice.commodity} at {latestPrice.marketName}, {latestPrice.marketArea}: {money(latestPrice.price)} / {latestPrice.unit} on {latestPrice.priceDate} ({latestPrice.source}){latestPrice.stale ? ' · stale observation' : ''}.{observedChange != null && earliestPrice ? ` Recorded change from ${earliestPrice.priceDate} (${money(earliestPrice.price)}) to ${latestPrice.priceDate}: ${observedChange >= 0 ? '+' : ''}${observedChange.toFixed(1)}%.` : ' Insufficient valid positive-price observations to calculate a historical change.'}</p>}
            {item.forecast_validation_wape == null || item.confidence.toLowerCase() === 'low' ? <p className="field-hint">Treat this suggestion conservatively: history or forecast confidence is limited.</p> : null}
          </article>;
        })}</div> : procurement && <div className="empty-state"><strong>No procurement recommendations returned</strong><p>The analysis service did not return any product recommendations.</p></div>}
    </section>

    <section className="panel"><div className="section-heading"><div><h2>Inventory risks</h2>
      <p>Analysis timestamp: {inventory?.analyzed_at ? new Date(inventory.analyzed_at).toLocaleString() : '—'}</p></div></div>
      {inventoryError && <div className="notice notice-error" role="alert">{inventoryError}</div>}
      {loading && !inventory ? <div className="loading-panel">Loading inventory insights…</div> : inventory?.risks.length ?
        <div className="table-scroll"><table><thead><tr><th>Product</th><th>Risk</th><th>Stock / threshold</th><th>Coverage</th><th>Confidence</th><th>Reason and alerts</th></tr></thead><tbody>
          {inventory.risks.map(risk => <tr key={risk.product_id}><td><strong>{risk.product_name}</strong><small>{risk.sku ?? 'No SKU'}</small></td>
            <td>{risk.risk_type.replaceAll('_', ' ')}</td><td>{risk.current_stock} / {risk.low_stock_threshold} {risk.unit}</td>
            <td>{risk.stock_coverage_days == null ? '—' : `${risk.stock_coverage_days.toFixed(1)} days`}</td>
            <td>{risk.confidence} · {risk.data_sufficiency}</td><td>{risk.reason}{risk.actionable_alerts.length > 0 && <ul>{risk.actionable_alerts.map((alert, i) => <li key={i}>{alert}</li>)}</ul>}</td></tr>)}
        </tbody></table></div> : inventory && <div className="empty-state"><strong>No inventory risks reported</strong><p>{inventory.product_count} products analyzed; no actionable risks were returned.</p></div>}
    </section>

    <section className="panel"><div className="section-heading"><div><h2>Latest wholesale market prices for your products</h2><p>Dated AGMARKNET mandi observations matched to your shop inventory (converted from ₹/quintal to ₹/kg where applicable).</p></div></div>
      {shopMarketPrices.length ? <div className="table-wrap"><table><thead><tr><th>Product</th><th>Market</th><th>Modal price</th><th>Min / Max</th><th>Observation date</th><th>Source</th><th>Freshness</th></tr></thead><tbody>
        {shopMarketPrices.map(item => <tr key={item.productId}>
          <td><strong>{item.productName}</strong>{item.mappedCommodity ? <small>{item.mappedCommodity}</small> : null}</td>
          <td>{item.marketName ? <>{item.marketName}<small>{item.marketArea}{item.state ? `, ${item.state}` : ''}</small></> : <small>{item.status === 'UNMAPPED' ? 'Not mapped' : 'No observation'}</small>}</td>
          <td>{item.modalPrice != null ? <>₹{item.modalPrice.toFixed(2)} / {item.sourceUnit}{item.normalizedModalPrice != null && item.normalizedUnit && item.normalizedUnit !== item.sourceUnit ? <small>₹{item.normalizedModalPrice.toFixed(2)} / {item.normalizedUnit}</small> : null}</> : 'Unavailable'}</td>
          <td>{item.minPrice != null || item.maxPrice != null ? <>₹{item.minPrice?.toFixed(2) ?? '—'} – ₹{item.maxPrice?.toFixed(2) ?? '—'}</> : '—'}</td>
          <td>{item.observationDate ?? '—'}</td>
          <td>{item.source ?? '—'}</td>
          <td>{item.observationDate ? (item.stale ? 'Stale' : 'Current') : 'No data'}</td>
        </tr>)}
      </tbody></table></div> : <div className="empty-state"><strong>No shop products found</strong></div>}
    </section>

    <section className="panel"><div className="section-heading"><div><h2>Upcoming festivals (next 7 days)</h2></div></div>
      {upcomingByDays.length ? <ul className="event-list">{upcomingByDays.map(event => {
        const linkedNames = (event.productIds ?? []).map(id => productById.get(id)?.name).filter((name): name is string => Boolean(name));
        const suggestedNames = (event.suggestedProductIds ?? []).filter(id => !(event.productIds ?? []).includes(id))
          .map(id => productById.get(id)?.name).filter((name): name is string => Boolean(name));
        return <li key={event.id}>
          <strong>{event.eventName}</strong>
          <span>{event.startDate === event.endDate ? event.startDate : `${event.startDate} to ${event.endDate}`}</span>
          {event.recommendedProducts && event.recommendedProducts.length > 0 && (
            <small>
              Recommended: {event.recommendedProducts.map(rec => `${rec.name} (${rec.inShop ? 'In shop' : 'New opportunity'})`).join(', ')}
            </small>
          )}
          {suggestedNames.length > 0 && <small>Suggested to buy: {suggestedNames.join(', ')}</small>}
          {linkedNames.length > 0 && <small>Linked products: {linkedNames.join(', ')}</small>}
        </li>;
      })}</ul>
        : <div className="empty-state"><strong>No upcoming festivals with product suggestions</strong></div>}
    </section>
  </div>;
}
