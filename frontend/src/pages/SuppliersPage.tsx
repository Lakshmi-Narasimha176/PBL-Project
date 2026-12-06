import { useEffect, useState } from 'react';
import { createSupplier, getSupplierPurchases, getSuppliers, setSupplierActive, updateSupplier,
  type Supplier, type SupplierRequest } from '../api/client';

const emptyRequest: SupplierRequest = { name: '', contactPerson: '', phoneNumber: '', emailAddress: '',
  fullAddress: '', city: '', state: '', pinCode: '', productsSupplied: '', paymentTerms: '', additionalNotes: '', active: true };

export function SuppliersPage() {
  const [suppliers, setSuppliers] = useState<Supplier[]>([]);
  const [search, setSearch] = useState('');
  const [active, setActive] = useState('all');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [feedback, setFeedback] = useState('');
  const [draft, setDraft] = useState<SupplierRequest>(emptyRequest);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [historyId, setHistoryId] = useState<number | null>(null);
  const [history, setHistory] = useState<Awaited<ReturnType<typeof getSupplierPurchases>> | null>(null);

  async function load() {
    const controller = new AbortController();
    setLoading(true);
    try {
      const result = await getSuppliers({ search: search || undefined,
        active: active === 'all' ? undefined : active === 'active' }, controller.signal);
      setSuppliers(result); setError('');
    } catch (reason) {
      if (!controller.signal.aborted) setError(reason instanceof Error ? reason.message : 'Suppliers could not be loaded.');
    } finally { if (!controller.signal.aborted) setLoading(false); }
  }

  useEffect(() => { void load(); }, [search, active]);

  async function submit(event: React.FormEvent) {
    event.preventDefault(); setError(''); setFeedback('');
    if (!/^\+?[0-9 ()-]{7,20}$/.test(draft.phoneNumber ?? '') && draft.phoneNumber) {
      setError('Enter a valid phone number.'); return;
    }
    if (draft.emailAddress && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(draft.emailAddress)) {
      setError('Enter a valid email address.'); return;
    }
    try {
      if (editingId) await updateSupplier(editingId, draft);
      else await createSupplier(draft);
      setFeedback(editingId ? 'Supplier updated.' : 'Supplier created.');
      setDraft(emptyRequest); setEditingId(null); await load();
    } catch (reason) { setError(reason instanceof Error ? reason.message : 'Supplier could not be saved.'); }
  }

  function edit(supplier: Supplier) {
    setEditingId(supplier.id);
    setDraft({ name: supplier.name, contactPerson: supplier.contactPerson ?? '', phoneNumber: supplier.phoneNumber ?? '',
      emailAddress: supplier.emailAddress ?? '', fullAddress: supplier.fullAddress ?? '', city: supplier.city ?? '',
      state: supplier.state ?? '', pinCode: supplier.pinCode ?? '', productsSupplied: supplier.productsSupplied ?? '',
      paymentTerms: supplier.paymentTerms ?? '', additionalNotes: supplier.additionalNotes ?? '', active: supplier.active });
  }

  async function status(supplier: Supplier) {
    try { await setSupplierActive(supplier.id, !supplier.active); setFeedback(`Supplier ${supplier.active ? 'deactivated' : 'activated'}.`); await load(); }
    catch (reason) { setError(reason instanceof Error ? reason.message : 'Supplier status could not be changed.'); }
  }

  async function showHistory(supplierId: number) {
    setHistoryId(supplierId);
    try { setHistory(await getSupplierPurchases(supplierId)); } catch (reason) { setError(reason instanceof Error ? reason.message : 'Purchase history could not be loaded.'); }
  }

  return <div className="workspace">
    <div className="page-heading"><div><p className="eyebrow">Procurement</p><h1>Supplier Management</h1><p className="intro">Manage suppliers and review real purchase history.</p></div></div>
    {error && <div className="notice notice-error">{error}</div>} {feedback && <div className="notice notice-success">{feedback}</div>}
    <section className="panel"><div className="filter-grid">
      <label>Search suppliers<input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Name, phone, or email" /></label>
      <label>Status<select value={active} onChange={(event) => setActive(event.target.value)}><option value="all">All suppliers</option><option value="active">Active</option><option value="inactive">Inactive</option></select></label>
    </div></section>
    <section className="panel"><div className="section-heading"><h2>{editingId ? 'Edit supplier' : 'Add supplier'}</h2></div>
      <form className="form-grid" onSubmit={submit}>
        <label>Name<input required maxLength={150} value={draft.name} onChange={(e) => setDraft({...draft, name: e.target.value})} /></label>
        <label>Contact person<input maxLength={150} value={draft.contactPerson ?? ''} onChange={(e) => setDraft({...draft, contactPerson: e.target.value})} /></label>
        <label>Phone number<input maxLength={32} value={draft.phoneNumber ?? ''} onChange={(e) => setDraft({...draft, phoneNumber: e.target.value})} /></label>
        <label>Email<input type="email" maxLength={255} value={draft.emailAddress ?? ''} onChange={(e) => setDraft({...draft, emailAddress: e.target.value})} /></label>
        <label className="field-wide">Business address<input maxLength={255} value={draft.fullAddress ?? ''} onChange={(e) => setDraft({...draft, fullAddress: e.target.value})} /></label>
        <label>City<input maxLength={100} value={draft.city ?? ''} onChange={(e) => setDraft({...draft, city: e.target.value})} /></label>
        <label>State<input maxLength={100} value={draft.state ?? ''} onChange={(e) => setDraft({...draft, state: e.target.value})} /></label>
        <label>PIN code<input maxLength={20} value={draft.pinCode ?? ''} onChange={(e) => setDraft({...draft, pinCode: e.target.value})} /></label>
        <label>Products supplied<input maxLength={255} value={draft.productsSupplied ?? ''} onChange={(e) => setDraft({...draft, productsSupplied: e.target.value})} /></label>
        <label>Payment terms<input maxLength={255} value={draft.paymentTerms ?? ''} onChange={(e) => setDraft({...draft, paymentTerms: e.target.value})} /></label>
        <label>Status<select value={draft.active ? 'active' : 'inactive'} onChange={(e) => setDraft({...draft, active: e.target.value === 'active'})}><option value="active">Active</option><option value="inactive">Inactive</option></select></label>
        <label className="field-wide">Notes<textarea maxLength={1000} value={draft.additionalNotes ?? ''} onChange={(e) => setDraft({...draft, additionalNotes: e.target.value})} /></label>
        <div className="action-buttons field-wide"><button className="button button-primary" type="submit">{editingId ? 'Update supplier' : 'Create supplier'}</button>{editingId && <button className="button button-secondary" type="button" onClick={() => { setEditingId(null); setDraft(emptyRequest); }}>Cancel</button>}</div>
      </form>
    </section>
    <section className="panel"><div className="section-heading"><h2>Suppliers</h2><p>{suppliers.length} record(s)</p></div>
      {loading ? <div className="loading-panel">Loading suppliers…</div> : suppliers.length === 0 ? <div className="empty-state"><strong>No suppliers found</strong></div> :
      <div className="table-scroll"><table><thead><tr><th>Supplier</th><th>Contact</th><th>Phone</th><th>Email</th><th>Status</th><th></th></tr></thead><tbody>
        {suppliers.map((supplier) => <tr key={supplier.id}><td><strong>{supplier.name}</strong><small>{supplier.fullAddress ?? 'No address'}</small></td><td>{supplier.contactPerson ?? '—'}</td><td>{supplier.phoneNumber ?? '—'}</td><td>{supplier.emailAddress ?? '—'}</td><td>{supplier.active ? 'Active' : 'Inactive'}</td><td><button className="text-button" type="button" onClick={() => edit(supplier)}>Edit</button><button className="text-button" type="button" onClick={() => void status(supplier)}>{supplier.active ? 'Deactivate' : 'Activate'}</button><button className="text-button" type="button" onClick={() => void showHistory(supplier.id)}>History</button></td></tr>)}
      </tbody></table></div>}
    </section>
    {historyId && history && <section className="panel"><div className="section-heading"><h2>Purchase history</h2><button className="text-button" type="button" onClick={() => setHistoryId(null)}>Close</button></div>
      {history.content.length === 0 ? <div className="empty-state">No purchase records.</div> : <div className="table-scroll"><table><thead><tr><th>Purchase</th><th>Date</th><th>Invoice</th><th>Amount</th><th>Payment</th><th>Status</th></tr></thead><tbody>{history.content.map((purchase) => <tr key={purchase.id}><td>#{purchase.id}</td><td>{new Date(purchase.purchasedAt).toLocaleString()}</td><td>{purchase.invoiceNumber ?? '—'}</td><td>{purchase.totalAmount.toLocaleString()}</td><td>{purchase.paymentStatus}</td><td>{purchase.status}</td></tr>)}</tbody></table></div>}
    </section>}
  </div>;
}
