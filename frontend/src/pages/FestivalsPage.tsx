import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { deleteFestivalEvent, getFestivalEvents, saveFestivalEvent } from '../api/client';
import type { FestivalEvent } from '../api/client';

const blank = { name: '', startDate: '', endDate: '', demandUplift: 1.2, notes: '' };

export function FestivalsPage() {
  const [items, setItems] = useState<FestivalEvent[]>([]);
  const [draft, setDraft] = useState(blank);
  const [editing, setEditing] = useState<number | undefined>();
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  async function reload(signal?: AbortSignal) {
    try { setItems(await getFestivalEvents(signal)); }
    catch (reason) { if (!signal?.aborted) setError(reason instanceof Error ? reason.message : 'Events could not be loaded.'); }
  }
  useEffect(() => { const controller = new AbortController(); void reload(controller.signal); return () => controller.abort(); }, []);
  function edit(event: FestivalEvent) {
    setEditing(event.id); setDraft({ name: event.name, startDate: event.startDate, endDate: event.endDate, demandUplift: event.demandUplift, notes: event.notes ?? '' });
  }
  async function submit(event: FormEvent) {
    event.preventDefault(); if (!draft.name.trim() || draft.endDate < draft.startDate) { setError('Enter a name and an end date on or after the start date.'); return; }
    setBusy(true); setError('');
    try { await saveFestivalEvent(draft, editing); setDraft(blank); setEditing(undefined); await reload(); }
    catch (reason) { setError(reason instanceof Error ? reason.message : 'Event could not be saved.'); }
    finally { setBusy(false); }
  }
  async function remove(id: number) {
    if (!window.confirm('Delete this festival event?')) return;
    try { await deleteFestivalEvent(id); await reload(); } catch (reason) { setError(reason instanceof Error ? reason.message : 'Event could not be deleted.'); }
  }
  return <div className="workspace">
    <div className="page-heading"><div><p className="eyebrow">Demand context</p><h1>Festivals</h1><p className="intro">Add local events to help procurement account for expected demand changes.</p></div></div>
    {error && <div className="notice notice-error" role="alert">{error}</div>}
    <form className="panel stack-form" onSubmit={submit}>
      <div className="section-heading"><h2>{editing ? 'Edit event' : 'Add event'}</h2></div>
      <div className="form-grid">
        <label>Event name<input required maxLength={150} value={draft.name} onChange={e => setDraft({...draft,name:e.target.value})} /></label>
        <label>Demand multiplier<input required type="number" min="0" max="10" step="0.01" value={draft.demandUplift} onChange={e => setDraft({...draft,demandUplift:Number(e.target.value)})} /></label>
        <label>Start date<input required type="date" value={draft.startDate} onChange={e => setDraft({...draft,startDate:e.target.value})} /></label>
        <label>End date<input required type="date" min={draft.startDate} value={draft.endDate} onChange={e => setDraft({...draft,endDate:e.target.value})} /></label>
        <label className="field-wide">Notes<input maxLength={1000} value={draft.notes} onChange={e => setDraft({...draft,notes:e.target.value})} /></label>
      </div>
      <div className="form-actions"><button className="button button-primary" disabled={busy}>{busy ? 'Saving…' : editing ? 'Save event' : 'Add event'}</button>{editing && <button type="button" className="button button-secondary" onClick={()=>{setEditing(undefined);setDraft(blank);}}>Cancel edit</button>}</div>
    </form>
    <section className="panel"><div className="section-heading"><h2>Saved events</h2></div>
      {items.length === 0 ? <p className="empty-state">No festival events saved yet.</p> : <div className="table-wrap"><table><thead><tr><th>Event</th><th>Dates</th><th>Multiplier</th><th>Actions</th></tr></thead><tbody>{items.map(item=><tr key={item.id}><td>{item.name}<small>{item.notes}</small></td><td>{item.startDate} – {item.endDate}</td><td>{item.demandUplift}×</td><td><button className="text-button" onClick={()=>edit(item)}>Edit</button> <button className="text-button" onClick={()=>void remove(item.id)}>Delete</button></td></tr>)}</tbody></table></div>}
    </section>
  </div>;
}
