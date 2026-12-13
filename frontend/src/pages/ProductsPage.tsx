import { useCallback, useEffect, useMemo, useState } from 'react';
import type { FormEvent } from 'react';
import { adjustProductStock, createProduct, deactivateProduct, getProducts, updateProduct } from '../api/client';
import type { Product, ProductRequest } from '../api/client';

const blank: ProductRequest & { openingStock: number } = {
  name: '', sku: '', category: '', unit: 'piece', purchasePrice: 0, sellingPrice: null,
  lowStockThreshold: 0, openingStock: 0,
};

function money(value: number | null) {
  return value === null ? '—' : `₹${value.toFixed(2)}`;
}

export function ProductsPage() {
  const [products, setProducts] = useState<Product[]>([]);
  const [search, setSearch] = useState('');
  const [status, setStatus] = useState('active');
  const [draft, setDraft] = useState(blank);
  const [editing, setEditing] = useState<number | null>(null);
  const [adjusting, setAdjusting] = useState<Product | null>(null);
  const [delta, setDelta] = useState('');
  const [reason, setReason] = useState('');
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [feedback, setFeedback] = useState('');

  const load = useCallback(async (signal?: AbortSignal) => {
    setLoading(true);
    try { setProducts(await getProducts(signal, search)); }
    catch (cause) { if (!signal?.aborted) setError(cause instanceof Error ? cause.message : 'Products could not be loaded.'); }
    finally { if (!signal?.aborted) setLoading(false); }
  }, [search]);

  useEffect(() => {
    const controller = new AbortController();
    void load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const visible = useMemo(() => products.filter(product => status === 'all' || product.active === (status === 'active')), [products, status]);

  function beginEdit(product: Product) {
    setEditing(product.id);
    setDraft({ name: product.name, sku: product.sku ?? '', category: product.category ?? '', unit: product.unit,
      purchasePrice: product.purchasePrice ?? 0, sellingPrice: product.sellingPrice,
      lowStockThreshold: product.lowStockThreshold, openingStock: 0 });
    setFeedback(''); setError('');
  }

  function resetForm() { setEditing(null); setDraft(blank); }

  async function submit(event: FormEvent) {
    event.preventDefault(); setSaving(true); setError(''); setFeedback('');
    const values: ProductRequest = { ...draft, name: draft.name.trim(), sku: draft.sku?.trim() || null,
      category: draft.category?.trim() || null, unit: draft.unit.trim() };
    try {
      if (editing !== null) await updateProduct(editing, values);
      else await createProduct({ ...values, openingStock: draft.openingStock });
      setFeedback(editing !== null ? 'Product updated.' : 'Product created.'); resetForm(); await load();
    } catch (cause) { setError(cause instanceof Error ? cause.message : 'Product could not be saved.'); }
    finally { setSaving(false); }
  }

  async function deactivate(product: Product) {
    if (!window.confirm(`Deactivate ${product.name}? Existing sales and purchase history will remain available.`)) return;
    setError(''); setFeedback('');
    try { await deactivateProduct(product.id); setFeedback(`${product.name} deactivated.`); await load(); }
    catch (cause) { setError(cause instanceof Error ? cause.message : 'Product could not be deactivated.'); }
  }

  async function submitAdjustment(event: FormEvent) {
    event.preventDefault(); if (!adjusting) return;
    setError(''); setFeedback('');
    try {
      await adjustProductStock(adjusting.id, Number(delta), reason.trim());
      setFeedback(`Inventory adjustment recorded for ${adjusting.name}.`);
      setAdjusting(null); setDelta(''); setReason(''); await load();
    } catch (cause) { setError(cause instanceof Error ? cause.message : 'Inventory adjustment failed.'); }
  }

  return <div className="workspace">
    <div className="page-heading"><div><p className="eyebrow">Catalogue</p><h1>Products &amp; inventory</h1>
      <p className="intro">Manage shop products, prices, stock thresholds, and auditable inventory adjustments.</p></div>
      <button className="button button-primary" type="button" onClick={() => { resetForm(); setError(''); }}>Add product</button></div>
    {error && <div className="notice notice-error" role="alert">{error}</div>}
    {feedback && <div className="notice notice-success" role="status">{feedback}</div>}
    <section className="panel">
      <div className="section-heading"><div><h2>{editing === null ? 'Add product' : 'Edit product'}</h2>
        <p>Selling price changes only when you enter and save a new value.</p></div></div>
      <form className="form-grid" onSubmit={event => void submit(event)}>
        <label>Product name *<input required maxLength={150} value={draft.name} onChange={e => setDraft({ ...draft, name: e.target.value })} /></label>
        <label>SKU / barcode<input maxLength={100} value={draft.sku ?? ''} onChange={e => setDraft({ ...draft, sku: e.target.value })} /></label>
        <label>Category<input maxLength={100} value={draft.category ?? ''} onChange={e => setDraft({ ...draft, category: e.target.value })} /></label>
        <label>Unit *<input required maxLength={32} value={draft.unit} onChange={e => setDraft({ ...draft, unit: e.target.value })} /></label>
        <label>Purchase price (₹) *<input required type="number" min="0" step="0.0001" value={draft.purchasePrice} onChange={e => setDraft({ ...draft, purchasePrice: Number(e.target.value) })} /></label>
        <label>Selling price (₹)<input type="number" min="0" step="0.0001" value={draft.sellingPrice ?? ''} onChange={e => setDraft({ ...draft, sellingPrice: e.target.value === '' ? null : Number(e.target.value) })} /></label>
        <label>Low stock threshold *<input required type="number" min="0" step="0.0001" value={draft.lowStockThreshold} onChange={e => setDraft({ ...draft, lowStockThreshold: Number(e.target.value) })} /></label>
        {editing === null && <label>Opening stock *<input required type="number" min="0" step="0.0001" value={draft.openingStock} onChange={e => setDraft({ ...draft, openingStock: Number(e.target.value) })} /></label>}
        <div className="action-buttons field-wide"><button className="button button-primary" disabled={saving} type="submit">{saving ? 'Saving…' : editing === null ? 'Create product' : 'Save changes'}</button>
          {editing !== null && <button className="button button-secondary" type="button" onClick={resetForm}>Cancel edit</button>}</div>
      </form>
    </section>

    <section className="panel">
      <div className="section-heading"><div><h2>Product catalogue</h2><p>{visible.length} product(s)</p></div></div>
      <div className="filter-grid"><label>Search products<input value={search} onChange={e => setSearch(e.target.value)} placeholder="Name or SKU" /></label>
        <label>Status<select value={status} onChange={e => setStatus(e.target.value)}><option value="active">Active</option><option value="inactive">Inactive</option><option value="all">All products</option></select></label></div>
      {loading ? <div className="loading-panel">Loading products…</div> : visible.length === 0 ? <div className="empty-state"><strong>No products found</strong><p>Add a product or change the search and status filters.</p></div> :
        <div className="table-scroll"><table><thead><tr><th>Product</th><th>Category / SKU</th><th>Stock</th><th>Purchase</th><th>Selling</th><th>Threshold</th><th>Status</th><th>Actions</th></tr></thead><tbody>
          {visible.map(product => <tr key={product.id}><td><strong>{product.name}</strong><small>{product.unit}</small></td>
            <td>{product.category ?? '—'}<small>{product.sku ?? 'No SKU'}</small></td>
            <td>{product.currentStock} {product.unit}{product.lowStock && <small className="stock-warning">Low stock</small>}</td>
            <td>{money(product.purchasePrice)}</td><td>{money(product.sellingPrice)}</td><td>{product.lowStockThreshold} {product.unit}</td><td>{product.active ? 'Active' : 'Inactive'}</td>
            <td><div className="action-buttons"><button className="text-button" type="button" onClick={() => beginEdit(product)}>Edit</button>
              {product.active && <><button className="text-button" type="button" onClick={() => { setAdjusting(product); setDelta(''); setReason(''); }}>Adjust stock</button>
                <button className="text-button" type="button" onClick={() => void deactivate(product)}>Deactivate</button></>}</div></td></tr>)}
        </tbody></table></div>}
    </section>

    {adjusting && <div className="modal-backdrop" role="presentation"><section className="modal" role="dialog" aria-modal="true" aria-labelledby="adjust-title">
      <h2 id="adjust-title">Adjust {adjusting.name}</h2><p>Enter a positive quantity to add stock or a negative quantity to remove it. This creates a stock movement record.</p>
      <form className="form-grid" onSubmit={event => void submitAdjustment(event)}>
        <label>Quantity change ({adjusting.unit}) *<input required type="number" step="0.0001" value={delta} onChange={e => setDelta(e.target.value)} /></label>
        <label className="field-wide">Reason *<input required maxLength={255} value={reason} onChange={e => setReason(e.target.value)} /></label>
        <div className="action-buttons field-wide"><button className="button button-primary" type="submit">Record adjustment</button>
          <button className="button button-secondary" type="button" onClick={() => setAdjusting(null)}>Cancel</button></div>
      </form>
    </section></div>}
  </div>;
}
