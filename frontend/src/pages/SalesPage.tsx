import { useCallback, useEffect, useMemo, useState } from 'react';
import type { FormEvent } from 'react';
import { createSale, getProducts, getSales } from '../api/client';
import type { Product, Sale } from '../api/client';

type CartLine = { productId: number; quantity: number; unitPrice: number };
const money = (amount: number) => `₹${amount.toFixed(2)}`;

export function SalesPage() {
  const [products, setProducts] = useState<Product[]>([]);
  const [sales, setSales] = useState<Sale[]>([]);
  const [cart, setCart] = useState<CartLine[]>([]);
  const [selectedId, setSelectedId] = useState('');
  const [quantity, setQuantity] = useState('1');
  const [discountPercent, setDiscountPercent] = useState('0');
  const [taxRate, setTaxRate] = useState('0');
  const [paymentMethod, setPaymentMethod] = useState('CASH');
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [feedback, setFeedback] = useState('');
  const [lastSale, setLastSale] = useState<Sale | null>(null);

  const load = useCallback(async (signal?: AbortSignal) => {
    setLoading(true);
    try {
      const [catalogue, history] = await Promise.all([getProducts(signal), getSales(0, 20, signal)]);
      setProducts(catalogue); setSales(history.content);
    } catch (cause) {
      if (!signal?.aborted) setError(cause instanceof Error ? cause.message : 'Sales data could not be loaded.');
    } finally { if (!signal?.aborted) setLoading(false); }
  }, []);

  useEffect(() => { const controller = new AbortController(); void load(controller.signal); return () => controller.abort(); }, [load]);
  const available = useMemo(() => products.filter(product => product.active && product.sellingPrice !== null), [products]);
  const subtotal = useMemo(() => cart.reduce((total, line) => total + line.quantity * line.unitPrice, 0), [cart]);
  const discount = Math.min(subtotal, subtotal * Math.max(0, Number(discountPercent) || 0) / 100);
  const taxable = subtotal - discount;
  const tax = taxable * Math.max(0, Number(taxRate) || 0) / 100;
  const total = taxable + tax;

  function addItem(event: FormEvent) {
    event.preventDefault(); setError('');
    const product = available.find(item => item.id === Number(selectedId));
    const amount = Number(quantity);
    if (!product || product.sellingPrice === null) { setError('Choose an active product with a selling price.'); return; }
    if (!Number.isFinite(amount) || amount <= 0) { setError('Quantity must be greater than zero.'); return; }
    setCart(current => [...current, { productId: product.id, quantity: amount, unitPrice: product.sellingPrice! }]);
    setSelectedId(''); setQuantity('1');
  }

  async function completeSale() {
    if (cart.length === 0) return;
    setSaving(true); setError(''); setFeedback(''); setLastSale(null);
    try {
      const saved = await createSale({ items: cart, discountAmount: Number(discount.toFixed(4)),
        taxRate: Number(taxRate), paymentMethod });
      setLastSale(saved); setFeedback(`Sale #${saved.id} completed and inventory updated.`);
      setCart([]); setDiscountPercent('0'); setTaxRate('0'); await load();
    } catch (cause) { setError(cause instanceof Error ? cause.message : 'Sale could not be completed. Check stock and try again.'); }
    finally { setSaving(false); }
  }

  return <div className="workspace">
    <div className="page-heading"><div><p className="eyebrow">Point of sale</p><h1>Sales &amp; billing</h1>
      <p className="intro">Create a bill from current shop products. Completed sales persist to the shared backend and deduct stock using its inventory rules.</p></div></div>
    {error && <div className="notice notice-error" role="alert">{error}</div>}
    {feedback && <div className="notice notice-success" role="status">{feedback}</div>}
    {lastSale && <section className="panel" aria-label="Completed bill"><div className="section-heading"><div><h2>Bill #{lastSale.id}</h2>
      <p>{new Date(lastSale.soldAt).toLocaleString()} · {lastSale.paymentMethod ?? 'Payment method not recorded'}</p></div><strong>{money(lastSale.totalAmount)}</strong></div>
      <div className="table-scroll"><table><thead><tr><th>Product</th><th>Quantity</th><th>Unit price</th><th>Line total</th></tr></thead><tbody>
        {lastSale.items.map(item => <tr key={`${item.lineNumber}-${item.productId}`}><td>{item.productName}</td><td>{item.quantity} {item.unit}</td><td>{money(item.unitPrice)}</td><td>{money(item.lineTotal)}</td></tr>)}
      </tbody></table></div><p>Subtotal {money(lastSale.subtotal)} · Discount {money(lastSale.discountAmount)} · Tax {money(lastSale.taxAmount)}</p></section>}

    <section className="panel"><div className="section-heading"><div><h2>Current bill</h2><p>Prices are taken from the saved product selling price.</p></div></div>
      {loading ? <div className="loading-panel">Loading products…</div> : <>
        <form className="form-grid" onSubmit={addItem}>
          <label>Product<select required value={selectedId} onChange={event => setSelectedId(event.target.value)}><option value="">Choose product</option>
            {available.map(product => <option key={product.id} value={product.id}>{product.name} · {money(product.sellingPrice!)} / {product.unit} · stock {product.currentStock}</option>)}</select></label>
          <label>Quantity<input required type="number" min="0.0001" step="0.0001" value={quantity} onChange={event => setQuantity(event.target.value)} /></label>
          <div className="action-buttons"><button className="button button-secondary" type="submit" disabled={!available.length}>Add to bill</button></div>
        </form>
        {cart.length === 0 ? <div className="empty-state"><strong>No items in this bill</strong><p>Add at least one product to complete a sale.</p></div> :
          <div className="table-scroll"><table><thead><tr><th>Product</th><th>Quantity</th><th>Price</th><th>Total</th><th></th></tr></thead><tbody>
            {cart.map((line, index) => { const product = products.find(item => item.id === line.productId)!; return <tr key={`${line.productId}-${index}`}>
              <td>{product.name}<small>Stock on record: {product.currentStock} {product.unit}</small></td><td>{line.quantity} {product.unit}</td><td>{money(line.unitPrice)}</td><td>{money(line.quantity * line.unitPrice)}</td>
              <td><button className="text-button" type="button" onClick={() => setCart(current => current.filter((_, i) => i !== index))}>Remove</button></td></tr>; })}
          </tbody></table></div>}
        <div className="form-grid sales-checkout-fields">
          <label>Bill discount (%)<input type="number" min="0" max="100" step="0.01" value={discountPercent} onChange={event => setDiscountPercent(event.target.value)} /></label>
          <label>Tax rate (%)<input type="number" min="0" max="100" step="0.01" value={taxRate} onChange={event => setTaxRate(event.target.value)} /></label>
          <label>Payment method<select value={paymentMethod} onChange={event => setPaymentMethod(event.target.value)}><option value="CASH">Cash</option><option value="UPI">UPI</option><option value="CARD">Card</option><option value="OTHER">Other</option></select></label>
          <dl className="sale-totals"><div><dt>Subtotal</dt><dd>{money(subtotal)}</dd></div><div><dt>Discount</dt><dd>{money(discount)}</dd></div><div><dt>Tax</dt><dd>{money(tax)}</dd></div><div><dt>Total due</dt><dd><strong>{money(total)}</strong></dd></div></dl>
        </div>
        <div className="action-buttons"><button className="button button-primary" type="button" disabled={saving || !cart.length} onClick={() => void completeSale()}>{saving ? 'Completing…' : 'Complete sale'}</button></div>
      </>}
    </section>

    <section className="panel"><div className="section-heading"><div><h2>Current inventory</h2><p>Shop stock refreshed from the shared product catalogue.</p></div></div>
      {loading ? <div className="loading-panel">Refreshing inventory…</div> : products.length === 0 ? <div className="empty-state"><strong>No products in this shop</strong></div> :
        <div className="table-scroll"><table><thead><tr><th>Product</th><th>Available on record</th><th>Low stock threshold</th><th>Status</th></tr></thead><tbody>
          {products.map(product => <tr key={product.id}><td>{product.name}</td><td>{product.currentStock} {product.unit}</td><td>{product.lowStockThreshold} {product.unit}</td><td>{product.active ? 'Active' : 'Inactive'}</td></tr>)}
        </tbody></table></div>}
    </section>

    <section className="panel"><div className="section-heading"><div><h2>Recent sales</h2><p>Most recent 20 sales for this shop.</p></div></div>
      {loading ? <div className="loading-panel">Loading sales…</div> : sales.length === 0 ? <div className="empty-state"><strong>No sales yet</strong></div> :
        <div className="table-scroll"><table><thead><tr><th>Sale</th><th>Date</th><th>Items</th><th>Payment</th><th>Total</th></tr></thead><tbody>
          {sales.map(sale => <tr key={sale.id}><td>#{sale.id}</td><td>{new Date(sale.soldAt).toLocaleString()}</td><td>{sale.items.length}</td><td>{sale.paymentMethod ?? '—'}</td><td>{money(sale.totalAmount)}</td></tr>)}
        </tbody></table></div>}
    </section>
  </div>;
}
