import { useCallback, useEffect, useMemo, useState } from 'react';
import type { FormEvent } from 'react';
import {
  analyzeFestivalEvent,
  deleteProductFestivalEvent,
  getProductFestivalEvents,
  getProducts,
  saveProductFestivalEvent,
  syncProductFestivalEvents,
} from '../api/client';
import type { FestivalAnalysis, Product, ProductFestivalEvent, ProductFestivalEventRequest } from '../api/client';

const today = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(new Date());
const addDays = (isoDate: string, days: number) => {
  const date = new Date(`${isoDate}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
};

const blank: ProductFestivalEventRequest = {
  eventName: '', state: '', city: '', startDate: '', endDate: '', productIds: [],
};

function quantity(value: number | null): string {
  return value === null ? '—' : Number(value.toFixed(2)).toString();
}

export function FestivalsPage() {
  const [items, setItems] = useState<ProductFestivalEvent[]>([]);
  const [products, setProducts] = useState<Product[]>([]);
  const [analyses, setAnalyses] = useState<Record<number, FestivalAnalysis>>({});
  const [draft, setDraft] = useState<ProductFestivalEventRequest>(blank);
  const [editing, setEditing] = useState<number | undefined>();
  const [error, setError] = useState('');
  const [status, setStatus] = useState('');
  const [busy, setBusy] = useState(false);
  const [windowDays, setWindowDays] = useState<7 | 365>(7);
  const activeProducts = useMemo(() => products.filter(product => product.active), [products]);

  const reload = useCallback(async (signal?: AbortSignal) => {
    try {
      const [events, catalog] = await Promise.all([
        getProductFestivalEvents(signal), getProducts(signal),
      ]);
      setItems(events);
      setProducts(catalog);
      const analysisEntries = await Promise.all(events.map(async event => {
        try { return [event.id, await analyzeFestivalEvent(event.id, signal)] as const; }
        catch { return null; }
      }));
      if (!signal?.aborted) {
        setAnalyses(Object.fromEntries(analysisEntries.filter((entry): entry is NonNullable<typeof entry> => entry !== null)));
        setError('');
      }
    } catch (reason) {
      if (!signal?.aborted) setError(reason instanceof Error ? reason.message : 'Festival events could not be loaded.');
    }
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    void reload(controller.signal);
    return () => controller.abort();
  }, [reload]);

  function edit(event: ProductFestivalEvent) {
    setEditing(event.id);
    setDraft({
      eventName: event.eventName, state: event.state ?? '', city: event.city ?? '',
      startDate: event.startDate, endDate: event.endDate,
      productIds: event.productIds.length ? event.productIds : (event.suggestedProductIds ?? []),
    });
  }

  function toggleProduct(productId: number) {
    setDraft(current => ({
      ...current,
      productIds: current.productIds.includes(productId)
        ? current.productIds.filter(id => id !== productId)
        : [...current.productIds, productId],
    }));
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    // Read the submitted controls as a fallback as well as React state. This keeps
    // date inputs reliable in browsers/automation that update the native control
    // before React's controlled-input change event is delivered.
    const form = event.currentTarget;
    const formData = new FormData(form);
    const submitted = {
      eventName: String(formData.get('eventName') ?? draft.eventName),
      state: String(formData.get('state') ?? draft.state ?? ''),
      city: String(formData.get('city') ?? draft.city ?? ''),
      startDate: String(formData.get('startDate') ?? draft.startDate),
      endDate: String(formData.get('endDate') ?? draft.endDate),
    };
    if (!submitted.eventName.trim() || !submitted.startDate || !submitted.endDate || submitted.endDate < submitted.startDate) {
      setError('Enter an event name and a valid date range.');
      return;
    }
    if (draft.productIds.length === 0) {
      setError('Select at least one product so demand is analyzed only for relevant items.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      await saveProductFestivalEvent({
        ...draft,
        ...submitted,
        eventName: submitted.eventName.trim(),
        state: submitted.state.trim() || undefined,
        city: submitted.city.trim() || undefined,
      }, editing);
      setDraft(blank);
      setEditing(undefined);
      await reload();
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Event could not be saved.');
    } finally {
      setBusy(false);
    }
  }

  async function remove(id: number) {
    if (!window.confirm('Delete this festival event?')) return;
    try {
      await deleteProductFestivalEvent(id);
      await reload();
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Event could not be deleted.');
    }
  }

  async function refreshCalendar() {
    setBusy(true);
    setError('');
    try {
      const result = await syncProductFestivalEvents();
      await reload();
      setStatus(`Calendar refreshed. ${result.importedCount} national or matching state dates checked.`);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Festival calendar could not be refreshed.');
    } finally {
      setBusy(false);
    }
  }

  return <div className="workspace">
    <div className="page-heading"><div>
      <p className="eyebrow">Evidence-based demand context</p>
      <h1>Festivals</h1>
      <p className="intro">Link each event to the products it affects. Historical sales determine product-specific demand changes; no blanket multiplier is applied.</p>
    </div><button className="button button-secondary" type="button" disabled={busy} onClick={() => void refreshCalendar()}>
      {busy ? 'Refreshing…' : 'Refresh public calendar'}
    </button></div>
    {error && <div className="notice notice-error" role="alert">{error}</div>}
    {status && <div className="notice notice-info" role="status">{status}</div>}
    <form className="panel stack-form" onSubmit={submit}>
      <div className="section-heading"><h2>{editing ? 'Edit event' : 'Add event'}</h2></div>
      {editing && items.find(item => item.id === editing)?.requiresProductReview &&
        <p className="notice notice-info">Suggested matches are preselected for review. Saving confirms the products that should be analyzed for this event.</p>}
      <div className="form-grid">
        <label>Event name<input name="eventName" required maxLength={120} value={draft.eventName}
          onChange={e => setDraft({ ...draft, eventName: e.target.value })} /></label>
        <label>State (for matching past events)<input name="state" maxLength={100} value={draft.state ?? ''}
          onChange={e => setDraft({ ...draft, state: e.target.value })} /></label>
        <label>City (for matching past events)<input name="city" maxLength={100} value={draft.city ?? ''}
          onChange={e => setDraft({ ...draft, city: e.target.value })} /></label>
        <label>Start date<input name="startDate" required type="date" value={draft.startDate}
          onChange={e => setDraft({ ...draft, startDate: e.target.value })} /></label>
        <label>End date<input name="endDate" required type="date" min={draft.startDate} value={draft.endDate}
          onChange={e => setDraft({ ...draft, endDate: e.target.value })} /></label>
      </div>
      <fieldset className="field-wide">
        <legend>Products affected</legend>
        <p>Select products that should be evaluated against prior matching festival periods.</p>
        {activeProducts.length === 0 ? <p className="empty-state">Add active products before configuring a festival.</p>
          : <div className="form-grid">{activeProducts.map(product => <label key={product.id}>
            <input type="checkbox" checked={draft.productIds.includes(product.id)}
              onChange={() => toggleProduct(product.id)} />
            {product.name}{product.category ? ` · ${product.category}` : ''}
          </label>)}</div>}
      </fieldset>
      <div className="form-actions">
        <button className="button button-primary" disabled={busy || activeProducts.length === 0}>
          {busy ? 'Saving…' : editing ? 'Save event' : 'Add event'}
        </button>
        {editing && <button type="button" className="button button-secondary"
          onClick={() => { setEditing(undefined); setDraft(blank); }}>Cancel edit</button>}
      </div>
    </form>
    <section className="panel"><div className="section-heading"><h2>Upcoming festivals</h2><div className="form-actions"><button type="button" className={windowDays === 7 ? 'button button-primary' : 'button button-secondary'} onClick={() => setWindowDays(7)}>Next 7 days</button><button type="button" className={windowDays === 365 ? 'button button-primary' : 'button button-secondary'} onClick={() => setWindowDays(365)}>Next 12 months</button></div></div>
      {(() => {
        const start = today();
        const cutoff = addDays(start, windowDays);
        const upcoming = items
          .filter(item => item.endDate >= start && item.startDate <= cutoff)
          .sort((a, b) => a.startDate.localeCompare(b.startDate));
        if (upcoming.length === 0) return <p className="empty-state">No festivals in the selected window.</p>;
        return <div className="stack-form">{upcoming.map(item => {
          const analysis = analyses[item.id];
          const daysAway = Math.round((new Date(`${item.startDate}T00:00:00Z`).getTime() - new Date(`${start}T00:00:00Z`).getTime()) / 86400000);
          const linkedNames = item.productIds.map(id => products.find(product => product.id === id)?.name ?? `#${id}`);
          const suggestedNames = (item.suggestedProductIds ?? [])
            .filter(id => !item.productIds.includes(id))
            .map(id => products.find(product => product.id === id)?.name ?? `#${id}`);
          const recs = item.recommendedProducts ?? [];
          const findShopProduct = (name: string) => {
            const needle = name.trim().toLowerCase();
            return products.find(p => {
              const pname = p.name.trim().toLowerCase();
              return pname === needle || pname.includes(needle) || needle.includes(pname);
            });
          };
          const readinessFor = (product: Product | undefined) => {
            if (!product) return 'New product opportunity';
            if (product.currentStock <= 0) return 'Out of stock';
            if (product.lowStock || product.currentStock <= product.lowStockThreshold) return 'Low stock';
            return 'Already stocked';
          };
          return <article className="panel" key={item.id}>
            <div className="section-heading"><div><h3>{item.eventName}</h3>
              <p>{item.startDate} – {item.endDate} · {daysAway <= 0 ? 'Today' : daysAway === 1 ? 'In 1 day' : `In ${daysAway} days`}{item.state ? ` · ${item.state}` : ' · National'}{item.dateTentative ? ' · Tentative date' : ''}{item.dateConfidence ? ` · Confidence: ${item.dateConfidence}` : ''}</p></div>
              <div><button type="button" className="text-button" onClick={() => edit(item)}>Edit</button>
                {' '}<button type="button" className="text-button" onClick={() => void remove(item.id)}>Delete</button></div>
            </div>
            {recs.length > 0 && (
              <div className="stack-form">
                <div>
                  <h4>A. Upcoming festival opportunities</h4>
                  <p className="field-hint">Products consumers typically purchase for {item.eventName}, independent of your current shop inventory.</p>
                  <ul>
                    {recs.map((rec) => (
                      <li key={rec.name}><strong>{rec.name}</strong> ({rec.category}) — {rec.reason}</li>
                    ))}
                  </ul>
                </div>
                <div>
                  <h4>B. My shop's stock readiness</h4>
                  <div className="table-wrap"><table><thead><tr><th>Item</th><th>Category</th><th>Status</th><th>On hand</th></tr></thead>
                    <tbody>{recs.map((rec) => {
                      const matched = findShopProduct(rec.name);
                      const readiness = readinessFor(matched);
                      return <tr key={rec.name}>
                        <td><strong>{rec.name}</strong>{matched && matched.name.toLowerCase() !== rec.name.toLowerCase() ? <small>Matched: {matched.name}</small> : null}</td>
                        <td>{rec.category}</td>
                        <td>{readiness}</td>
                        <td>{matched ? `${quantity(matched.currentStock)} ${matched.unit}` : '—'}</td>
                      </tr>;
                    })}</tbody>
                  </table></div>
                </div>
                <div>
                  <h4>C. Owner action recommendations</h4>
                  <div className="table-wrap"><table><thead><tr><th>Product</th><th>Festival &amp; date</th><th>Reason</th><th>Existing qty</th><th>Suggested qty</th><th>Est. cost</th><th>Evidence &amp; confidence</th></tr></thead>
                    <tbody>{recs.map((rec) => {
                      const matched = findShopProduct(rec.name);
                      const signal = matched ? analysis?.products.find(s => s.productId === matched.id) : undefined;
                      const hasEvidence = signal && signal.suggestedAdditionalQuantity !== null && signal.direction === 'INCREASE';
                      const estCost = hasEvidence && matched?.purchasePrice != null
                        ? signal.suggestedAdditionalQuantity! * matched.purchasePrice
                        : null;
                      return <tr key={rec.name}>
                        <td><strong>{rec.name}</strong></td>
                        <td>{item.eventName}<small>{item.startDate}</small></td>
                        <td>{rec.reason}</td>
                        <td>{matched ? `${quantity(matched.currentStock)} ${matched.unit}` : 'Not stocked'}</td>
                        <td>{hasEvidence ? `${quantity(signal.suggestedAdditionalQuantity)} ${matched?.unit ?? ''}` : '—'}</td>
                        <td>{estCost !== null ? `₹${estCost.toFixed(2)}` : '—'}</td>
                        <td>{hasEvidence ? `Historical sales (${signal.confidence})` : 'Festival pattern (no shop sales history)'}</td>
                      </tr>;
                    })}</tbody>
                  </table></div>
                </div>
              </div>
            )}
            {suggestedNames.length > 0 && <p>Matched shop products: {suggestedNames.join(', ')}</p>}
            {linkedNames.length > 0 && <p>Linked products: {linkedNames.join(', ')}</p>}
            {analysis && analysis.dataSufficiency !== 'INSUFFICIENT_HISTORY' && analysis.products.length > 0 &&
              <div className="table-wrap"><table><thead><tr><th>Product</th><th>Normal/day</th><th>Event/day</th><th>Change</th><th>Signal</th><th>Confidence</th></tr></thead>
                <tbody>{analysis.products.map(signal => <tr key={signal.productId}>
                  <td>{signal.productName}</td><td>{quantity(signal.normalDailyQuantity)}</td>
                  <td>{quantity(signal.eventDailyQuantity)}</td>
                  <td>{signal.demandChangePercent === null ? '—' : `${signal.demandChangePercent.toFixed(1)}%`}</td>
                  <td>{signal.direction}</td><td>{signal.confidence}</td>
                </tr>)}</tbody></table></div>}
          </article>;
        })}</div>;
      })()}
    </section>
  </div>;
}
