import { useEffect, useState } from 'react';
import {
  analyzeFestivalEvent,
  deleteFestivalEvent,
  getFestivalEvents,
  getProducts,
  saveFestivalEvent,
  type FestivalAnalysis,
  type FestivalEvent,
  type FestivalEventRequest,
  type Product,
} from '../api/client';

const blank: FestivalEventRequest = { eventName: '', state: '', city: '', startDate: '', endDate: '', productIds: [] };

export function FestivalsPage() {
  const [events, setEvents] = useState<FestivalEvent[]>([]);
  const [products, setProducts] = useState<Product[]>([]);
  const [draft, setDraft] = useState<FestivalEventRequest>(blank);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [analysis, setAnalysis] = useState<FestivalAnalysis | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [analyzingId, setAnalyzingId] = useState<number | null>(null);
  const [error, setError] = useState('');
  const [feedback, setFeedback] = useState('');

  async function load(signal?: AbortSignal) {
    setLoading(true);
    try {
      const [loadedEvents, loadedProducts] = await Promise.all([getFestivalEvents(signal), getProducts(signal)]);
      setEvents(loadedEvents);
      setProducts(loadedProducts.filter((product) => product.active));
      setError('');
    } catch (reason) {
      if (!signal?.aborted) setError(reason instanceof Error ? reason.message : 'Festival events could not be loaded.');
    } finally {
      if (!signal?.aborted) setLoading(false);
    }
  }

  useEffect(() => {
    const controller = new AbortController();
    void load(controller.signal);
    return () => controller.abort();
  }, []);

  function toggleProduct(id: number) {
    const selected = new Set(draft.productIds);
    if (selected.has(id)) selected.delete(id); else selected.add(id);
    setDraft({ ...draft, productIds: [...selected] });
  }

  function edit(event: FestivalEvent) {
    setEditingId(event.id);
    setDraft({ eventName: event.eventName, state: event.state ?? '', city: event.city ?? '',
      startDate: event.startDate, endDate: event.endDate, productIds: event.productIds });
    setAnalysis(null);
    setFeedback('');
  }

  async function submit(e: React.FormEvent) {
    e.preventDefault(); setSaving(true); setError(''); setFeedback('');
    try {
      await saveFestivalEvent(draft, editingId ?? undefined);
      setDraft(blank); setEditingId(null); setAnalysis(null);
      setFeedback(editingId ? 'Event updated.' : 'Event saved.');
      await load();
    } catch (reason) { setError(reason instanceof Error ? reason.message : 'Event could not be saved.'); }
    finally { setSaving(false); }
  }

  async function remove(event: FestivalEvent) {
    if (!window.confirm(`Delete ${event.eventName} (${event.startDate})?`)) return;
    setError(''); setFeedback('');
    try {
      await deleteFestivalEvent(event.id);
      if (analysis?.eventId === event.id) setAnalysis(null);
      setFeedback('Event deleted.'); await load();
    } catch (reason) { setError(reason instanceof Error ? reason.message : 'Event could not be deleted.'); }
  }

  async function inspect(event: FestivalEvent) {
    setAnalyzingId(event.id); setError(''); setAnalysis(null);
    const controller = new AbortController();
    try { setAnalysis(await analyzeFestivalEvent(event.id, controller.signal)); }
    catch (reason) { setError(reason instanceof Error ? reason.message : 'Historical analysis is unavailable.'); }
    finally { setAnalyzingId(null); }
  }

  return <div className="workspace">
    <div className="page-heading"><div><p className="eyebrow">Demand intelligence</p><h1>Festival & seasonal events</h1>
      <p className="intro">Record relevant event dates for your shop and compare matching historical sales.</p></div>
      <button className="button button-secondary" type="button" onClick={() => void load()}>Refresh</button></div>
    {error && <div className="notice notice-error" role="alert">{error}</div>}
    {feedback && <div className="notice notice-success" role="status">{feedback}</div>}
    <section className="panel"><div className="section-heading"><div><h2>{editingId ? 'Edit event occurrence' : 'Configure event occurrence'}</h2>
      <p>Enter dates from a calendar you trust. Each year’s dates are entered separately.</p></div></div>
      <form className="form-grid" onSubmit={submit}>
        <label>Event name<input required maxLength={120} value={draft.eventName} placeholder="Diwali, Ugadi, local harvest event…"
          onChange={(e) => setDraft({ ...draft, eventName: e.target.value })} /></label>
        <label>State / region<input maxLength={100} value={draft.state ?? ''} onChange={(e) => setDraft({ ...draft, state: e.target.value })} /></label>
        <label>City / locality<input maxLength={100} value={draft.city ?? ''} onChange={(e) => setDraft({ ...draft, city: e.target.value })} /></label>
        <label>Start date<input required type="date" value={draft.startDate} onChange={(e) => setDraft({ ...draft, startDate: e.target.value })} /></label>
        <label>End date<input required type="date" min={draft.startDate || undefined} value={draft.endDate} onChange={(e) => setDraft({ ...draft, endDate: e.target.value })} /></label>
        <div className="field-wide"><strong>Products relevant to this event</strong>
          {products.length === 0 ? <p className="empty-state">No active products are available.</p> :
            <div className="event-product-picker">{products.map((product) => <label key={product.id}>
              <input type="checkbox" checked={draft.productIds.includes(product.id)} onChange={() => toggleProduct(product.id)} />
              {product.name}{product.sku ? ` · ${product.sku}` : ''}
            </label>)}</div>}
        </div>
        <div className="action-buttons field-wide"><button className="button button-primary" type="submit" disabled={saving}>
          {saving ? 'Saving…' : editingId ? 'Update event' : 'Save event'}</button>
          {editingId && <button className="button button-secondary" type="button" onClick={() => { setEditingId(null); setDraft(blank); }}>Cancel</button>}
        </div>
      </form>
    </section>
    <section className="panel"><div className="section-heading"><div><h2>Configured occurrences</h2>
      <p>Historical comparison uses the 28 days before each matching occurrence as its normal-sales baseline.</p></div><span>{events.length} event(s)</span></div>
      {loading ? <div className="loading-panel">Loading events…</div> : events.length === 0 ?
        <div className="empty-state"><strong>No events configured.</strong><p>Add a past occurrence for analysis and a future occurrence for planning.</p></div> :
        <div className="table-scroll"><table><thead><tr><th>Event</th><th>Region</th><th>Dates</th><th>Products</th><th>Actions</th></tr></thead><tbody>
          {events.map((event) => <tr key={event.id}><td><strong>{event.eventName}</strong></td>
            <td>{[event.city, event.state].filter(Boolean).join(', ') || 'Shop-wide'}</td>
            <td>{event.startDate} – {event.endDate}</td><td>{event.productIds.length}</td><td>
              <button className="text-button" type="button" onClick={() => void inspect(event)} disabled={analyzingId === event.id}>
                {analyzingId === event.id ? 'Analyzing…' : 'Analyze'}</button>
              <button className="text-button" type="button" onClick={() => edit(event)}>Edit</button>
              <button className="text-button" type="button" onClick={() => void remove(event)}>Delete</button>
            </td></tr>)}
        </tbody></table></div>}
    </section>
    {analysis && <section className="panel"><div className="section-heading"><div><h2>Historical demand: {analysis.eventName}</h2>
      <p>{analysis.startDate} – {analysis.endDate} · {analysis.historicalOccurrencesUsed} comparable occurrence(s) · {analysis.dataSufficiency === 'SUFFICIENT' ? 'Historical evidence available' : 'Insufficient historical evidence'}</p></div></div>
      <p className="note">The additional quantity is historical incremental demand only. It does not account for current stock, outstanding orders, lead time, budget, or expiry. Treat it as an observation, not an order.</p>
      {analysis.products.length === 0 ? <div className="empty-state">No products are associated with this event.</div> :
        <div className="table-scroll"><table><thead><tr><th>Product</th><th>Normal / day</th><th>Event / day</th><th>Change</th><th>Observed direction</th><th>Estimated extra units</th><th>Confidence</th></tr></thead><tbody>
          {analysis.products.map((signal) => <tr key={signal.productId}><td>{signal.productName}</td>
            <td>{signal.normalDailyQuantity?.toFixed(2) ?? '—'}</td><td>{signal.eventDailyQuantity?.toFixed(2) ?? '—'}</td>
            <td>{signal.demandChangePercent === null ? '—' : `${signal.demandChangePercent.toFixed(1)}%`}</td>
            <td>{signal.direction.replaceAll('_', ' ').toLowerCase()}</td>
            <td>{signal.suggestedAdditionalQuantity?.toFixed(2) ?? '—'}</td><td>{signal.confidence}</td></tr>)}
        </tbody></table></div>}
      {analysis.products.map((signal) => <p className="note" key={`explain-${signal.productId}`}>{signal.productName}: {signal.explanation}</p>)}
    </section>}
  </div>;
}
