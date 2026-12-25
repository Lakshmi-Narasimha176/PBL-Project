import { useEffect, useMemo, useRef, useState } from 'react';
import type { ChangeEvent, FormEvent } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import {
  cancelPurchase,
  createProduct,
  createSupplier,
  getDashboard,
  getProducts,
  getPurchase,
  getPurchaseInvoiceFile,
  getPurchases,
  getSuppliers,
  orderPurchase,
  receivePurchase,
  savePurchase,
  updatePurchasePayment,
  uploadPurchaseInvoice,
} from '../api/client';
import type {
  Page,
  PaymentStatus,
  Product,
  Purchase,
  PurchaseRequest,
  PurchaseStatus,
  PurchaseSummary,
  Supplier,
} from '../api/client';

const currency = new Intl.NumberFormat(undefined, {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 2,
  maximumFractionDigits: 4,
});
const quantityFormat = new Intl.NumberFormat(undefined, { maximumFractionDigits: 2 });
const paymentStatuses: PaymentStatus[] = ['UNPAID', 'PARTIAL', 'PAID'];
const receivingStatuses: PurchaseStatus[] = ['DRAFT', 'ORDERED', 'PARTIALLY_RECEIVED', 'RECEIVED', 'CANCELLED'];

function money(value: number) {
  return currency.format(value);
}

function round4(value: number) {
  return Math.round((value + Number.EPSILON) * 10000) / 10000;
}

function localDateTimeValue(value?: string) {
  const date = value ? new Date(value) : new Date();
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60000);
  return local.toISOString().slice(0, 16);
}

function productLabel(product: Product) {
  return `${product.name} · ${product.sku || `#${product.id}`}`;
}

function normalizedMatchText(value: string) {
  return value.toLowerCase().normalize('NFKD').replace(/\p{M}/gu, '').replace(/[^a-z0-9]/g, '');
}

function textSimilarity(left: string, right: string) {
  const a = normalizedMatchText(left);
  const b = normalizedMatchText(right);
  if (!a || !b) return 0;
  if (a === b) return 1;
  const previous = Array.from({ length: b.length + 1 }, (_, index) => index);
  for (let i = 1; i <= a.length; i += 1) {
    let diagonal = previous[0];
    previous[0] = i;
    for (let j = 1; j <= b.length; j += 1) {
      const above = previous[j];
      previous[j] = Math.min(previous[j] + 1, previous[j - 1] + 1, diagonal + (a[i - 1] === b[j - 1] ? 0 : 1));
      diagonal = above;
    }
  }
  return 1 - previous[b.length] / Math.max(a.length, b.length);
}

interface LineInput {
  productId: number;
  quantity: number;
  unitCost: number;
  discountAmount: number;
  taxRate: number;
}

interface PurchaseFormProps {
  products: Product[];
  suppliers: Supplier[];
  purchase?: Purchase;
  onSaved: (purchase: Purchase) => void;
  onCreateSupplier: (name: string) => Promise<Supplier>;
  onCancel: () => void;
}

function PurchaseForm({ products, suppliers, purchase, onSaved, onCreateSupplier, onCancel }: PurchaseFormProps) {
  const [supplierId, setSupplierId] = useState(purchase?.supplierId ? String(purchase.supplierId) : '');
  const [purchasedAt, setPurchasedAt] = useState(localDateTimeValue(purchase?.purchasedAt));
  const [invoiceNumber, setInvoiceNumber] = useState(purchase?.invoiceNumber ?? '');
  const [invoiceDate, setInvoiceDate] = useState(purchase?.invoiceDate ?? '');
  const [paymentStatus, setPaymentStatus] = useState<PaymentStatus>(purchase?.paymentStatus ?? 'UNPAID');
  const [paymentMethod, setPaymentMethod] = useState(purchase?.paymentMethod ?? '');
  const [notes, setNotes] = useState(purchase?.notes ?? '');
  const [additionalCharges, setAdditionalCharges] = useState(purchase?.additionalCharges ?? 0);
  const [lines, setLines] = useState<LineInput[]>(purchase?.items.map((item) => ({
    productId: item.productId,
    quantity: item.quantity,
    unitCost: item.unitCost,
    discountAmount: item.discountAmount,
    taxRate: item.taxRate,
  })) ?? []);
  const [productSearch, setProductSearch] = useState('');
  const [addingSupplier, setAddingSupplier] = useState(false);
  const [supplierName, setSupplierName] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  const calculated = useMemo(() => {
    const bases = lines.map((line) => round4(line.quantity * line.unitCost));
    const subtotal = round4(bases.reduce((sum, base) => sum + base, 0));
    const discount = round4(lines.reduce((sum, line) => sum + line.discountAmount, 0));
    const tax = round4(lines.reduce((sum, line, index) =>
      sum + round4(Math.max(0, bases[index] - line.discountAmount) * line.taxRate / 100), 0));
    return { subtotal, discount, tax, total: round4(subtotal - discount + tax + Number(additionalCharges || 0)) };
  }, [additionalCharges, lines]);

  function addProduct() {
    const found = products.find((product) => productLabel(product).toLowerCase() === productSearch.trim().toLowerCase());
    if (!found) {
      setError('Choose a product from the matching suggestions.');
      return;
    }
    if (lines.some((line) => line.productId === found.id)) {
      setError('This product is already on the purchase. Update its quantity below.');
      return;
    }
    setLines([...lines, {
      productId: found.id,
      quantity: 1,
      unitCost: found.purchasePrice ?? 0,
      discountAmount: 0,
      taxRate: 0,
    }]);
    setProductSearch('');
    setError('');
  }

  function changeLine(index: number, field: keyof Omit<LineInput, 'productId'>, value: string) {
    const numeric = Number(value);
    setLines(lines.map((line, current) => current === index ? { ...line, [field]: Number.isFinite(numeric) ? numeric : 0 } : line));
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError('');
    if (lines.length === 0) {
      setError('Add at least one product before saving.');
      return;
    }
    if (lines.some((line) => line.quantity <= 0 || line.unitCost < 0 || line.discountAmount < 0 || line.taxRate < 0)) {
      setError('Quantities must be positive; prices, discounts, and tax rates cannot be negative.');
      return;
    }
    if (lines.some((line) => line.discountAmount > line.quantity * line.unitCost)) {
      setError('A line discount cannot exceed its pre-tax amount.');
      return;
    }
    setSaving(true);
    try {
      const request: PurchaseRequest = {
        supplierId: supplierId ? Number(supplierId) : null,
        purchasedAt: new Date(purchasedAt).toISOString(),
        invoiceNumber: invoiceNumber.trim() || null,
        invoiceDate: invoiceDate || null,
        paymentStatus,
        paymentMethod: paymentMethod.trim() || null,
        notes: notes.trim() || null,
        additionalCharges: Number(additionalCharges || 0),
        items: lines.map((line) => ({ ...line })),
      };
      onSaved(await savePurchase(request, purchase?.status === 'DRAFT' ? purchase.id : undefined));
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'The purchase could not be saved.');
    } finally {
      setSaving(false);
    }
  }

  async function submitSupplier() {
    if (!supplierName.trim()) return;
    try {
      const supplier = await onCreateSupplier(supplierName.trim());
      setSupplierId(String(supplier.id));
      setSupplierName('');
      setAddingSupplier(false);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Supplier could not be added.');
    }
  }

  return (
    <section className="workspace">
      <div className="page-heading">
        <div><p className="eyebrow">Purchasing</p><h1>{purchase ? `Edit draft #${purchase.id}` : 'New purchase'}</h1>
          <p className="intro">Purchase ID is assigned by the backend when this draft is saved.</p></div>
        <button className="button button-secondary" type="button" onClick={onCancel}>Back to history</button>
      </div>
      <form className="panel purchase-form" onSubmit={submit}>
        <div className="section-heading"><h2>Purchase information</h2></div>
        <div className="form-grid">
          <label>Purchase date<input required type="datetime-local" value={purchasedAt} onChange={(event) => setPurchasedAt(event.target.value)} /></label>
          <label>Supplier
            <select value={supplierId} onChange={(event) => setSupplierId(event.target.value)}>
              <option value="">No supplier selected</option>
              {suppliers.map((supplier) => <option value={supplier.id} key={supplier.id}>{supplier.name}</option>)}
            </select>
          </label>
          <label>Supplier invoice number<input maxLength={100} value={invoiceNumber} onChange={(event) => setInvoiceNumber(event.target.value)} /></label>
          <label>Invoice date<input type="date" value={invoiceDate} onChange={(event) => setInvoiceDate(event.target.value)} /></label>
          <label>Payment status<select value={paymentStatus} onChange={(event) => setPaymentStatus(event.target.value as PaymentStatus)}>
            {paymentStatuses.map((status) => <option key={status} value={status}>{status}</option>)}
          </select></label>
          <label>Payment method<input maxLength={32} placeholder="Cash, bank transfer…" value={paymentMethod} onChange={(event) => setPaymentMethod(event.target.value)} /></label>
          <label className="field-wide">Notes<textarea maxLength={1000} rows={2} value={notes} onChange={(event) => setNotes(event.target.value)} /></label>
        </div>
        <div className="supplier-quick-add">
          {addingSupplier ? (
            <div className="inline-form">
              <label>Add supplier<input autoFocus required maxLength={150} value={supplierName}
                onChange={(event) => setSupplierName(event.target.value)} /></label>
              <button className="button button-secondary" type="button" onClick={submitSupplier}>Save supplier</button>
              <button className="text-button" type="button" onClick={() => setAddingSupplier(false)}>Cancel</button>
            </div>
          ) : <button className="text-button" type="button" onClick={() => setAddingSupplier(true)}>+ Add supplier</button>}
        </div>

        <div className="section-heading product-section-heading">
          <div><h2>Products</h2><p>Select existing shop products and record actual invoice costs.</p></div>
        </div>
        <div className="product-picker">
          <label htmlFor="purchase-product-search">Search products</label>
          <div className="picker-controls">
            <input id="purchase-product-search" list="purchase-products" value={productSearch}
              onChange={(event) => setProductSearch(event.target.value)} placeholder="Product name or SKU" />
            <datalist id="purchase-products">
              {products.filter((product) => !lines.some((line) => line.productId === product.id))
                .map((product) => <option key={product.id} value={productLabel(product)} />)}
            </datalist>
            <button type="button" className="button button-secondary" onClick={addProduct}>Add product</button>
          </div>
        </div>
        {lines.length === 0 ? <p className="empty-state">Search for a product to start this purchase.</p> : (
          <div className="table-scroll">
            <table className="purchase-lines">
              <thead><tr><th>Product / SKU</th><th>Ordered qty</th><th>Unit cost</th><th>Discount</th><th>Tax %</th><th>Line total</th><th></th></tr></thead>
              <tbody>{lines.map((line, index) => {
                const product = products.find((item) => item.id === line.productId);
                const base = round4(line.quantity * line.unitCost);
                const tax = round4(Math.max(0, base - line.discountAmount) * line.taxRate / 100);
                const total = round4(base - line.discountAmount + tax);
                return <tr key={line.productId}>
                  <td><strong>{product?.name ?? `Product #${line.productId}`}</strong><small>{product?.sku ?? 'No SKU'} · {product?.unit}</small></td>
                  <td><input aria-label={`${product?.name} quantity`} type="number" min="0.0001" step="0.0001"
                    value={line.quantity} onChange={(event) => changeLine(index, 'quantity', event.target.value)} /></td>
                  <td><input aria-label={`${product?.name} unit cost`} type="number" min="0" step="0.0001"
                    value={line.unitCost} onChange={(event) => changeLine(index, 'unitCost', event.target.value)} /></td>
                  <td><input aria-label={`${product?.name} discount`} type="number" min="0" step="0.0001"
                    value={line.discountAmount} onChange={(event) => changeLine(index, 'discountAmount', event.target.value)} /></td>
                  <td><input aria-label={`${product?.name} tax rate`} type="number" min="0" step="0.0001"
                    value={line.taxRate} onChange={(event) => changeLine(index, 'taxRate', event.target.value)} /></td>
                  <td>{money(total)}</td>
                  <td><button className="icon-button" type="button" aria-label={`Remove ${product?.name}`}
                    onClick={() => setLines(lines.filter((_, current) => current !== index))}>×</button></td>
                </tr>;
              })}</tbody>
            </table>
          </div>
        )}
        <div className="purchase-totals">
          <label>Additional charges<input type="number" min="0" step="0.0001" value={additionalCharges}
            onChange={(event) => setAdditionalCharges(Number(event.target.value))} /></label>
          <dl>
            <div><dt>Subtotal</dt><dd>{money(calculated.subtotal)}</dd></div>
            <div><dt>Discount</dt><dd>−{money(calculated.discount)}</dd></div>
            <div><dt>Tax</dt><dd>{money(calculated.tax)}</dd></div>
            <div><dt>Additional charges</dt><dd>{money(Number(additionalCharges || 0))}</dd></div>
            <div className="grand-total"><dt>Grand total</dt><dd>{money(calculated.total)}</dd></div>
          </dl>
        </div>
        {error && <p className="form-error" role="alert">{error}</p>}
        <div className="form-actions">
          <button type="button" className="button button-secondary" onClick={onCancel}>Cancel</button>
          <button type="submit" className="button button-primary" disabled={saving}>{saving ? 'Saving…' : 'Save as draft'}</button>
        </div>
      </form>
    </section>
  );
}

interface OCRReviewProps {
  products: Product[];
  suppliers: Supplier[];
  onCreate: (request: PurchaseRequest, file: File, autoReceive: boolean) => Promise<void>;
  onBack: () => void;
}

function OCRReview({ products, suppliers, onCreate, onBack }: OCRReviewProps) {
  const [catalog, setCatalog] = useState(products);
  const [file, setFile] = useState<File | null>(null);
  const [supplierId, setSupplierId] = useState('');
  const [invoiceNumber, setInvoiceNumber] = useState('');
  const [invoiceDate, setInvoiceDate] = useState('');
  const [lines, setLines] = useState<{productId:string;quantity:number;unitCost:number;discountAmount:number;taxRate:number;ocrName?:string;sourceUnit?:string;batchNumber?:string;expiryDate?:string;newProductUnit?:string}[]>([{productId:'',quantity:1,unitCost:0,discountAmount:0,taxRate:0}]);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [ocrStatus, setOcrStatus] = useState('');
  const [ocrSupplierName, setOcrSupplierName] = useState('');
  const [ocrLanguages, setOcrLanguages] = useState('eng');
  const [autoReceive, setAutoReceive] = useState(true);
  const ocrController = useRef<AbortController | null>(null);
  const previewUrl = useMemo(() => file ? URL.createObjectURL(file) : '', [file]);

  useEffect(() => () => {
    if (previewUrl) URL.revokeObjectURL(previewUrl);
    ocrController.current?.abort();
  }, [previewUrl]);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!file) {
      setError('Choose an invoice file to preview first.');
      return;
    }
    const validLines = lines.filter((line) => line.productId || line.ocrName?.trim());
    if (validLines.length === 0) {
      setError('Upload a bill image with readable items or add at least one product line.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      const updatedCatalog = [...catalog];
      const resolvedItems: PurchaseRequest['items'] = [];
      for (const line of validLines) {
        let productId = line.productId ? Number(line.productId) : 0;
        if (!productId && line.ocrName?.trim()) {
          const existing = updatedCatalog.find((p) => normalizedMatchText(p.name) === normalizedMatchText(line.ocrName!));
          if (existing) {
            productId = existing.id;
          } else {
            const unit = (line.newProductUnit || line.sourceUnit || 'piece').trim();
            const created = await createProduct({
              name: line.ocrName.trim(),
              sku: null,
              category: null,
              unit,
              purchasePrice: line.unitCost,
              sellingPrice: null,
              lowStockThreshold: 0,
              openingStock: 0,
            });
            updatedCatalog.push(created);
            productId = created.id;
          }
        }
        resolvedItems.push({
          productId,
          quantity: line.quantity,
          unitCost: line.unitCost,
          discountAmount: line.discountAmount,
          taxRate: line.taxRate,
          suggestedBatchNumber: line.batchNumber?.trim() || undefined,
          suggestedExpiryDate: line.expiryDate || undefined,
        });
      }
      setCatalog(updatedCatalog);
      await onCreate({
        supplierId: supplierId ? Number(supplierId) : null,
        purchasedAt: new Date().toISOString(),
        invoiceNumber: invoiceNumber.trim() || null,
        invoiceDate: invoiceDate || null,
        paymentStatus: 'UNPAID',
        paymentMethod: null,
        notes: `Created from bill image: ${file.name}`,
        additionalCharges: 0,
        items: resolvedItems,
      }, file, autoReceive);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Could not create the purchase draft.');
    } finally {
      setBusy(false);
    }
  }

  async function selectFile(event: ChangeEvent<HTMLInputElement>) {
    const selected = event.target.files?.[0] ?? null;
    ocrController.current?.abort();
    setFile(selected);
    setError('');
    setOcrStatus('');
    if (!selected) return;
    if (!selected.type.startsWith('image/') && selected.type !== 'application/pdf') {
      setError('Choose a PDF or image file.');
      setFile(null);
      return;
    }
    if (selected.size > 20 * 1024 * 1024) {
      setError('Invoice files must be 20 MB or smaller.');
      setFile(null);
      return;
    }
    const controller = new AbortController();
    ocrController.current = controller;
    setOcrStatus('Reading invoice locally…');
    try {
      const { invoiceOcrProvider } = await import('../api/invoiceOcr');
      const extraction = await invoiceOcrProvider.extract(selected, controller.signal, ocrLanguages);
      if (controller.signal.aborted) return;
      if (extraction.invoiceNumber) setInvoiceNumber(extraction.invoiceNumber);
      if (extraction.invoiceDate) setInvoiceDate(extraction.invoiceDate);
      if (extraction.supplierName) {
        setOcrSupplierName(extraction.supplierName);
        const supplier = suppliers.find((item) => textSimilarity(item.name, extraction.supplierName!) >= 0.92);
        if (supplier) setSupplierId(String(supplier.id));
      }
      const extractedLines = extraction.items.map(item => {
        const match = catalog.map(product => ({ product, score: Math.max(
          textSimilarity(product.name, item.productName),
          product.sku ? textSimilarity(product.sku, item.productName) : 0,
        ) })).sort((left, right) => right.score - left.score)[0];
        return {productId:match && match.score >= 0.80 ? String(match.product.id) : '',
          quantity:item.quantity,unitCost:item.unitCost,discountAmount:item.discountAmount??0,
          taxRate:item.taxRate??0,ocrName:item.productName,sourceUnit:item.unit,
          newProductUnit: item.unit || 'piece',
          batchNumber:item.batchNumber,expiryDate:item.expiryDate};
      });
      if(extractedLines.length) setLines(extractedLines);
      const fields = [extraction.supplierName, extraction.invoiceNumber, extraction.invoiceDate]
        .filter(Boolean).length + extraction.items.length;
      const confidence = extraction.confidencePercent == null ? '' : ` OCR confidence: ${extraction.confidencePercent}%.`;
      const warnings = extraction.warnings?.length ? ` ${extraction.warnings.join(' ')}` : '';
      setOcrStatus(fields ? `Read suggestions from ${extraction.items.length} item line(s) across ${extraction.pageCount ?? 1} page(s).${confidence} Verify every field before saving.${warnings}`
        : `No fields could be read reliably. Enter invoice details manually.${confidence}${warnings}`);
    } catch (reason) {
      if (!controller.signal.aborted) {
        setOcrStatus('');
        setError(reason instanceof Error ? `Could not read this invoice: ${reason.message}` : 'Could not read this invoice. Enter details manually.');
      }
    }
  }

  async function createCatalogProduct(index: number) {
    const line = lines[index];
    if (!line?.ocrName?.trim() || !line.newProductUnit) {
      setError('Enter the catalog unit before creating this product. Opening stock will be zero until receipt.');
      return;
    }
    setBusy(true); setError('');
    try {
      const product = await createProduct({
        name: line.ocrName.trim(), sku: null, category: null, unit: line.newProductUnit,
        purchasePrice: line.unitCost, sellingPrice: null, lowStockThreshold: 0, openingStock: 0,
      });
      setCatalog(current => [...current, product]);
      setLines(current => current.map((item, itemIndex) => itemIndex === index
        ? { ...item, productId: String(product.id) } : item));
      setOcrStatus(`Added ${product.name} to the catalog with zero opening stock. Review the purchase line before confirming receipt.`);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'The proposed catalog product could not be created.');
    } finally { setBusy(false); }
  }

  return (
    <section className="workspace">
      <div className="page-heading"><div><p className="eyebrow">Invoice preparation</p><h1>Review invoice</h1>
        <p className="intro">Read invoice suggestions locally, then verify every field before creating a draft.</p></div>
        <button className="button button-secondary" type="button" onClick={onBack}>Back to history</button>
      </div>
      <div className="notice notice-info">
        The invoice is read in this browser. The file is uploaded and stored only when you create the draft. OCR suggestions can be incomplete or incorrect; verify all details against the original.
      </div>
      <div className="ocr-grid">
        <section className="panel">
          <h2>Invoice document</h2>
          <label>OCR language<select value={ocrLanguages} onChange={(event) => setOcrLanguages(event.target.value)}>
            <option value="eng">English</option><option value="eng+hin">English and Hindi</option>
            <option value="eng+tam">English and Tamil</option><option value="eng+tel">English and Telugu</option>
            <option value="eng+kan">English and Kannada</option><option value="eng+mar">English and Marathi</option>
          </select></label>
          <p className="field-hint">Additional language models may need to download the first time you use them.</p>
          <label className="upload-field">Choose PDF or image<input type="file" accept="application/pdf,image/*" onChange={(event) => void selectFile(event)} /></label>
          {file && <p className="field-hint">{file.name} · {Math.ceil(file.size / 1024)} KB</p>}
          {ocrStatus && <p className="field-hint" role="status">{ocrStatus}</p>}
          {file && previewUrl && file.type.startsWith('image/') && <img className="invoice-preview" src={previewUrl} alt="Selected invoice preview" />}
          {file && file.type === 'application/pdf' && <object className="invoice-preview pdf-preview" data={previewUrl} type="application/pdf" aria-label="Selected PDF invoice preview">
            <a href={previewUrl} target="_blank" rel="noreferrer">Open invoice PDF in a new tab</a>
          </object>}
        </section>
        <form className="panel stack-form" onSubmit={handleSubmit}>
          <h2>Manually reviewed information</h2>
          <label>Supplier{ocrSupplierName && <small> OCR suggestion: {ocrSupplierName}</small>}<select value={supplierId} onChange={(event) => setSupplierId(event.target.value)}>
            <option value="">Select supplier</option>{suppliers.map((supplier) => <option key={supplier.id} value={supplier.id}>{supplier.name}</option>)}
          </select></label>
          <label>Invoice number<input maxLength={100} value={invoiceNumber} onChange={(event) => setInvoiceNumber(event.target.value)} /></label>
          <label>Invoice date<input type="date" value={invoiceDate} onChange={(event) => setInvoiceDate(event.target.value)} /></label>
          <h3>Invoice lines</h3>
          {lines.map((line,index)=><div className="panel stack-form" key={index}><div className="section-heading"><h4>Line {index+1}</h4>{lines.length>1&&<button type="button" className="text-button" onClick={()=>setLines(current=>current.filter((_,i)=>i!==index))}>Remove</button>}</div>
            {line.ocrName && <p className="field-hint">OCR description: {line.ocrName}{!line.productId && ' — no strong catalog match. Check spelling and unit, then add a catalog product before confirming this draft.'}</p>}
            <div className="form-grid">
              <label>Suggested lot number<input maxLength={100} value={line.batchNumber ?? ''}
                onChange={event => setLines(current => current.map((item,i)=>i===index?{...item,batchNumber:event.target.value}:item))} /></label>
              <label>Suggested expiry date<input type="date" value={line.expiryDate ?? ''}
                onChange={event => setLines(current => current.map((item,i)=>i===index?{...item,expiryDate:event.target.value}:item))} /></label>
            </div>
            <label>Match product (optional — new items auto-add)<select value={line.productId} onChange={event=>setLines(current=>current.map((item,i)=>i===index?{...item,productId:event.target.value}:item))}><option value="">Auto-add as new product</option>{catalog.map(product=><option key={product.id} value={product.id}>{productLabel(product)}</option>)}</select></label>
            {line.ocrName && !line.productId && <div className="notice notice-info">
              <p>OCR description: {line.ocrName}. No strong catalog match was found.</p>
              <div className="inline-form"><label>New product unit<select value={line.newProductUnit ?? ''}
                onChange={event => setLines(current => current.map((item,i)=>i===index?{...item,newProductUnit:event.target.value}:item))}>
                <option value="">Choose unit</option>{['piece','pack','g','kg','ml','L'].map(unit=><option key={unit} value={unit}>{unit}</option>)}
              </select></label><button type="button" className="button button-secondary" disabled={busy}
                onClick={() => void createCatalogProduct(index)}>Create catalog product (zero stock)</button></div>
            </div>}
            <div className="form-grid"><label>Quantity<input required type="number" min="0.0001" step="0.0001" value={line.quantity} onChange={event=>setLines(current=>current.map((item,i)=>i===index?{...item,quantity:Number(event.target.value)}:item))}/></label><label>Unit cost<input required type="number" min="0" step="0.0001" value={line.unitCost} onChange={event=>setLines(current=>current.map((item,i)=>i===index?{...item,unitCost:Number(event.target.value)}:item))}/></label><label>Discount<input type="number" min="0" step="0.0001" value={line.discountAmount} onChange={event=>setLines(current=>current.map((item,i)=>i===index?{...item,discountAmount:Number(event.target.value)}:item))}/></label><label>Tax rate (%)<input type="number" min="0" step="0.01" value={line.taxRate} onChange={event=>setLines(current=>current.map((item,i)=>i===index?{...item,taxRate:Number(event.target.value)}:item))}/></label></div>
            <p className="field-hint">Calculated line total: {money(round4(line.quantity*line.unitCost-line.discountAmount+(line.quantity*line.unitCost-line.discountAmount)*line.taxRate/100))}</p></div>)}
          <button type="button" className="button button-secondary" onClick={()=>setLines(current=>[...current,{productId:'',quantity:1,unitCost:0,discountAmount:0,taxRate:0}])}>Add invoice line</button>
          <label><input type="checkbox" checked={autoReceive} onChange={event => setAutoReceive(event.target.checked)} /> Automatically increase stock for existing items and add new items to my shop</label>
          {error && <p className="form-error" role="alert">{error}</p>}
          <button className="button button-primary" type="submit" disabled={busy}>{busy ? 'Updating stock…' : (autoReceive ? 'Add items & update stock' : 'Confirm details and create draft')}</button>
        </form>
      </div>
    </section>
  );
}

export function PurchasesPage() {
  const navigate = useNavigate();
  const { purchaseId } = useParams();
  const [searchParams] = useSearchParams();
  const [purchase, setPurchase] = useState<Purchase | null>(null);
  const [page, setPage] = useState<Page<PurchaseSummary> | null>(null);
  const [products, setProducts] = useState<Product[]>([]);
  const [suppliers, setSuppliers] = useState<Supplier[]>([]);
  const [fromDashboard, setFromDashboard] = useState<{
    todayAmount: number;
    monthlyAmount: number;
    totalAmount: number;
    invoiceCount: number;
    pendingReceipts: number;
    recentlyReceived: { id: number; supplierName: string | null; amount: number; purchasedAt: string; status: string }[];
  } | null>(null);
  const [view, setView] = useState<'history' | 'create' | 'ocr'>('history');
  const [search, setSearch] = useState('');
  const [status, setStatus] = useState('');
  const [paymentStatus, setPaymentStatus] = useState(searchParams.get('paymentStatus') ?? '');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [pageIndex, setPageIndex] = useState(0);
  const [refresh, setRefresh] = useState(0);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [receiveTargets, setReceiveTargets] = useState<Record<number, number>>({});
  const [receiveBatchNumbers, setReceiveBatchNumbers] = useState<Record<number, string>>({});
  const [receiveExpiryDates, setReceiveExpiryDates] = useState<Record<number, string>>({});
  const [newPaymentStatus, setNewPaymentStatus] = useState<PaymentStatus>('UNPAID');
  const [newPaymentMethod, setNewPaymentMethod] = useState('');
  const [actionBusy, setActionBusy] = useState(false);
  const [feedback, setFeedback] = useState('');
  const [sort, setSort] = useState('date_desc');

  useEffect(() => {
    const controller = new AbortController();
    Promise.all([getProducts(controller.signal), getSuppliers({ active: true }, controller.signal), getDashboard(30, controller.signal)])
      .then(([productList, supplierList, dashboard]) => {
        setProducts(productList.filter((product) => product.active));
        setSuppliers(supplierList);
        setFromDashboard(dashboard.purchases);
      })
      .catch((reason: unknown) => {
        if (!controller.signal.aborted) setError(reason instanceof Error ? reason.message : 'Purchase workspace data could not be loaded.');
      });
    return () => controller.abort();
  }, [refresh]);

  useEffect(() => {
    if (!purchaseId) {
      setPurchase(null);
      return;
    }
    const controller = new AbortController();
    setLoading(true);
    getPurchase(Number(purchaseId), controller.signal)
      .then((result) => {
        setPurchase(result);
        setNewPaymentStatus(result.paymentStatus);
        setNewPaymentMethod(result.paymentMethod ?? '');
        setReceiveTargets(Object.fromEntries(result.items.map((item) => [item.id, item.receivedQuantity])));
        setError('');
      })
      .catch((reason: unknown) => {
        if (!controller.signal.aborted) setError(reason instanceof Error ? reason.message : 'Purchase details could not be loaded.');
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [purchaseId, refresh]);

  useEffect(() => {
    if (purchaseId) return;
    const controller = new AbortController();
    setLoading(true);
    const from = fromDate ? `${fromDate}T00:00:00Z` : undefined;
    let to: string | undefined;
    if (toDate) {
      const exclusiveEnd = new Date(`${toDate}T00:00:00Z`);
      exclusiveEnd.setUTCDate(exclusiveEnd.getUTCDate() + 1);
      to = exclusiveEnd.toISOString();
    }
    getPurchases({ search, status, paymentStatus, from, to, page: pageIndex, sort }, controller.signal)
      .then(setPage)
      .catch((reason: unknown) => {
        if (!controller.signal.aborted) setError(reason instanceof Error ? reason.message : 'Purchase history could not be loaded.');
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [search, status, paymentStatus, fromDate, toDate, pageIndex, sort, purchaseId, refresh]);

  async function addSupplier(name: string) {
    const supplier = await createSupplier(name);
    setSuppliers([...suppliers, supplier].sort((a, b) => a.name.localeCompare(b.name)));
    return supplier;
  }

  function showPurchase(result: Purchase) {
    setFeedback(`Purchase #${result.id} saved as ${result.status.toLowerCase().replaceAll('_', ' ')}.`);
    setView('history');
    navigate(`/purchases/${result.id}`);
    setRefresh((value) => value + 1);
  }

  async function createFromReview(request: PurchaseRequest, file: File, autoReceive: boolean) {
    let result = await savePurchase(request);
    try { await uploadPurchaseInvoice(result.id, file); }
    catch (uploadErr) {
      setFeedback(`Purchase #${result.id} saved (${uploadErr instanceof Error ? uploadErr.message : 'invoice file storage unavailable'}).`);
    }
    if (autoReceive) {
      result = await orderPurchase(result.id);
      result = await receivePurchase(result.id, result.items.map((item) => ({
        purchaseItemId: item.id,
        receivedQuantity: item.quantity,
        batchNumber: item.suggestedBatchNumber || undefined,
        expiryDate: item.suggestedExpiryDate || undefined,
      })));
      setFeedback(`Purchase #${result.id} received! Existing item quantities increased and new items added.`);
    }
    showPurchase(result);
  }

  async function performAction(action: () => Promise<Purchase>, message: (result: Purchase) => string) {
    if (!purchase) return;
    setActionBusy(true);
    setError('');
    try {
      const result = await action();
      setPurchase(result);
      setReceiveTargets(Object.fromEntries(result.items.map((item) => [item.id, item.receivedQuantity])));
      setFeedback(message(result));
      setRefresh((value) => value + 1);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'The purchase action could not be completed.');
    } finally {
      setActionBusy(false);
    }
  }

  async function downloadInvoice() {
    if(!purchase)return;setError('');
    try{const blob=await getPurchaseInvoiceFile(purchase.id);const url=URL.createObjectURL(blob);const anchor=document.createElement('a');anchor.href=url;anchor.download=`purchase-${purchase.id}-invoice`;anchor.click();URL.revokeObjectURL(url);}
    catch(reason){setError(reason instanceof Error?reason.message:'Invoice file could not be downloaded.');}
  }

  async function savePayment(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!purchase) return;
    await performAction(
      () => updatePurchasePayment(purchase.id, newPaymentStatus, newPaymentMethod),
      () => 'Payment information updated.',
    );
  }

  async function receiveStock(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!purchase) return;
    await performAction(
      () => receivePurchase(purchase.id, purchase.items.map((item) => ({
        purchaseItemId: item.id,
        receivedQuantity: Number(receiveTargets[item.id] ?? item.receivedQuantity),
        batchNumber: receiveBatchNumbers[item.id] || item.suggestedBatchNumber || undefined,
        expiryDate: receiveExpiryDates[item.id] || item.suggestedExpiryDate || undefined,
      }))),
      (result) => `Receipt saved. Purchase status: ${result.status.toLowerCase().replaceAll('_', ' ')}.`,
    );
  }

  if (purchaseId) {
    if (loading && !purchase) return <div className="workspace"><p className="loading-panel">Loading purchase details…</p></div>;
    if (!purchase) return <div className="workspace"><div className="notice notice-error" role="alert">{error || 'Purchase not found.'}</div>
      <button className="button button-secondary" onClick={() => navigate('/purchases')}>Back to history</button></div>;
    return (
      <section className="workspace">
        <div className="page-heading">
          <div><p className="eyebrow">Purchase details</p><h1>Purchase #{purchase.id}</h1>
            <p className="intro">{purchase.supplierName ?? 'No supplier'} · {new Date(purchase.purchasedAt).toLocaleString()}</p></div>
          <div className="form-actions">
            <button className="button button-secondary" onClick={() => window.print()}>Print / Save PDF</button>
            <button className="button button-secondary" onClick={() => navigate('/purchases')}>Purchase history</button>
          </div>
        </div>
        {feedback && <div className="notice notice-success" role="status">{feedback}</div>}
        {error && <div className="notice notice-error" role="alert">{error}</div>}
        <div className="purchase-status-row"><span className="badge badge-large">{purchase.status.replaceAll('_', ' ')}</span>
          <span className={`badge ${purchase.paymentStatus === 'PAID' ? 'badge-success' : 'badge-warning'}`}>{purchase.paymentStatus}</span>
          {purchase.invoiceNumber && <span>Invoice {purchase.invoiceNumber}</span>}
        </div>
        <div className="content-grid">
          <section className="panel">
            <div className="section-heading"><h2>Purchase information</h2>{purchase.invoiceDocumentAttached&&<button type="button" className="button button-secondary" onClick={()=>void downloadInvoice()}>Download invoice file</button>}</div>
            <dl className="detail-list">
              <div><dt>Supplier</dt><dd>{purchase.supplierName ?? '—'}</dd></div>
              <div><dt>Purchase ID</dt><dd>#{purchase.id}</dd></div>
              <div><dt>Purchase date</dt><dd>{new Date(purchase.purchasedAt).toLocaleString()}</dd></div>
              <div><dt>Invoice date</dt><dd>{purchase.invoiceDate ?? '—'}</dd></div>
              <div><dt>Payment method</dt><dd>{purchase.paymentMethod ?? '—'}</dd></div>
              <div><dt>Notes</dt><dd>{purchase.notes ?? '—'}</dd></div>
            </dl>
          </section>
          <section className="panel">
            <div className="section-heading"><h2>Totals</h2></div>
            <dl className="total-list">
              <div><dt>Subtotal</dt><dd>{money(purchase.subtotal)}</dd></div>
              <div><dt>Discount</dt><dd>−{money(purchase.discountAmount)}</dd></div>
              <div><dt>Tax</dt><dd>{money(purchase.taxAmount)}</dd></div>
              <div><dt>Additional charges</dt><dd>{money(purchase.additionalCharges)}</dd></div>
              <div className="grand-total"><dt>Grand total</dt><dd>{money(purchase.totalAmount)}</dd></div>
            </dl>
          </section>
        </div>
        <section className="panel">
          <div className="section-heading"><div><h2>Purchased products</h2><p>Stock changes only when received quantity is confirmed below.</p></div></div>
          <div className="table-scroll">
            <table><thead><tr><th>Product</th><th>Ordered</th><th>Received</th><th>Remaining</th><th>Unit cost</th><th>Discount</th><th>Tax</th><th>Total</th></tr></thead>
              <tbody>{purchase.items.map((item) => (
                <tr key={item.id}>
                  <td><strong>{item.productName}</strong><small>{item.sku ?? 'No SKU'}</small></td>
                  <td>{quantityFormat.format(item.quantity)} {item.unit}</td>
                  <td>{quantityFormat.format(item.receivedQuantity)}</td>
                  <td>{quantityFormat.format(item.remainingQuantity)}</td>
                  <td>{money(item.unitCost)}</td>
                  <td>{money(item.discountAmount)}</td>
                  <td>{quantityFormat.format(item.taxRate)}% · {money(item.taxAmount)}</td>
                  <td>{money(item.lineTotal)}</td>
                </tr>
              ))}</tbody>
            </table>
          </div>
        </section>
        <div className="content-grid">
          <section className="panel">
            <div className="section-heading"><div><h2>Receive stock</h2><p>Enter cumulative received quantity for each line. Repeating the same values will not add stock twice.</p></div></div>
            {purchase.status !== 'ORDERED' && purchase.status !== 'PARTIALLY_RECEIVED' ? (
              <p className="empty-state">{purchase.status === 'DRAFT'
                ? 'Mark this purchase as ordered before receiving stock.'
                : 'This purchase cannot receive more stock.'}</p>
            ) : (
              <form className="stack-form" onSubmit={receiveStock}>
                {purchase.items.map((item) => <label key={item.id}>
                  {item.productName} · already received {quantityFormat.format(item.receivedQuantity)} of {quantityFormat.format(item.quantity)}
                  <input type="number" min={item.receivedQuantity} max={item.quantity} step="0.0001"
                    value={receiveTargets[item.id] ?? item.receivedQuantity}
                    onChange={(event) => {
                      const value = Number(event.target.value);
                      setReceiveTargets((current) => ({ ...current, [item.id]: value }));
                    }} />
                  <input type="text" maxLength={100} placeholder="Batch number (optional)"
                    value={receiveBatchNumbers[item.id] ?? item.suggestedBatchNumber ?? ''}
                    onChange={(event) => {
                      const value = event.target.value;
                      setReceiveBatchNumbers((current) => ({ ...current, [item.id]: value }));
                    }} />
                  <input type="date" aria-label={`Expiry date for ${item.productName}`}
                    value={receiveExpiryDates[item.id] ?? item.suggestedExpiryDate ?? ''}
                    onChange={(event) => setReceiveExpiryDates({ ...receiveExpiryDates, [item.id]: event.target.value })} />
                </label>)}
                <button className="button button-primary" type="submit" disabled={actionBusy}>Confirm received quantities</button>
              </form>
            )}
          </section>
          <section className="panel">
            <div className="section-heading"><h2>Payment and actions</h2></div>
            <form className="stack-form" onSubmit={savePayment}>
              <label>Payment status<select value={newPaymentStatus} onChange={(event) => setNewPaymentStatus(event.target.value as PaymentStatus)}>
                {paymentStatuses.map((value) => <option value={value} key={value}>{value}</option>)}
              </select></label>
              <label>Payment method<input maxLength={32} value={newPaymentMethod} onChange={(event) => setNewPaymentMethod(event.target.value)} /></label>
              <button className="button button-secondary" type="submit" disabled={actionBusy || purchase.status === 'CANCELLED'}>Update payment</button>
            </form>
            <div className="action-buttons">
              {purchase.status === 'DRAFT' && <button className="button button-secondary" disabled={actionBusy}
                onClick={() => performAction(() => orderPurchase(purchase.id), () => 'Purchase marked as ordered.')}>Mark as ordered</button>}
              {(purchase.status === 'DRAFT' || purchase.status === 'ORDERED') && <button className="button button-danger" disabled={actionBusy}
                onClick={() => performAction(() => cancelPurchase(purchase.id), () => 'Purchase cancelled.')}>Cancel purchase</button>}
            </div>
          </section>
        </div>
        <section className="panel">
          <div className="section-heading"><div><h2>Receiving history</h2><p>Append-only stock movement references for this purchase.</p></div></div>
          {purchase.items.every((item) => item.stockMovements.length === 0) ? <p className="empty-state">No stock has been received.</p> : (
            <div className="table-scroll"><table><thead><tr><th>Product</th><th>Movement ID</th><th>Quantity added</th><th>Recorded at</th></tr></thead><tbody>
              {purchase.items.flatMap((item) => item.stockMovements.map((movement) => <tr key={movement.movementId}>
                <td>{item.productName}</td><td>#{movement.movementId}</td><td>{quantityFormat.format(movement.quantityAdded)} {item.unit}</td>
                <td>{new Date(movement.recordedAt).toLocaleString()}</td>
              </tr>))}
            </tbody></table></div>
          )}
        </section>
      </section>
    );
  }

  if (view === 'create') {
    return <PurchaseForm products={products} suppliers={suppliers} onSaved={showPurchase}
      onCreateSupplier={addSupplier} onCancel={() => setView('history')} />;
  }
  if (view === 'ocr') {
    return <OCRReview products={products} suppliers={suppliers} onCreate={createFromReview}
      onBack={() => setView('history')} />;
  }

  const sortedPurchases = page?.content ?? [];

  return (
    <section className="workspace">
      <div className="page-heading">
        <div><p className="eyebrow">Purchasing</p><h1>Purchase management</h1>
          <p className="intro">Record supplier invoices and receive stock into inventory with an auditable history.</p></div>
        <div className="form-actions">
          <button className="button button-secondary" onClick={() => setView('ocr')}>Scan bill image (auto-update stock)</button>
          <button className="button button-primary" onClick={() => setView('create')}>+ New purchase</button>
        </div>
      </div>
      {feedback && <div className="notice notice-success" role="status">{feedback}</div>}
      {error && <div className="notice notice-error" role="alert">{error}</div>}
      {fromDashboard && <div className="metric-grid purchase-metrics">
        <Metric label="Today's purchase amount" value={money(fromDashboard.todayAmount)} />
        <Metric label="Monthly purchase amount" value={money(fromDashboard.monthlyAmount)} />
        <Metric label="All-time purchases" value={money(fromDashboard.totalAmount)} />
        <Metric label="Purchase invoices" value={String(fromDashboard.invoiceCount)} />
        <Metric label="Pending receipts" value={String(fromDashboard.pendingReceipts)} />
      </div>}
      {fromDashboard && <section className="panel">
        <div className="section-heading"><div><h2>Recently received stock</h2><p>Confirmed partial or full receipts.</p></div></div>
        {fromDashboard.recentlyReceived.length === 0 ? <p className="empty-state">No receipts recorded yet.</p> : (
          <div className="recent-receipts">{fromDashboard.recentlyReceived.map((item) => (
            <Link to={`/purchases/${item.id}`} key={item.id}>
              <strong>Purchase #{item.id}</strong><span>{item.supplierName ?? 'No supplier'}</span>
              <span>{new Date(item.purchasedAt).toLocaleDateString()}</span><strong>{money(item.amount)}</strong>
            </Link>
          ))}</div>
        )}
      </section>}
      <section className="panel">
        <div className="section-heading"><div><h2>Purchase history</h2><p>{page?.totalElements ?? 0} matching purchase(s)</p></div></div>
        <div className="filter-grid">
          <label>Search ID, supplier, invoice<input value={search} onChange={(event) => { setSearch(event.target.value); setPageIndex(0); }}
            placeholder="Search purchases" /></label>
          <label>Receiving status<select value={status} onChange={(event) => { setStatus(event.target.value); setPageIndex(0); }}>
            <option value="">All statuses</option>{receivingStatuses.map((value) => <option key={value} value={value}>{value.replaceAll('_', ' ')}</option>)}
          </select></label>
          <label>Payment status<select value={paymentStatus} onChange={(event) => { setPaymentStatus(event.target.value); setPageIndex(0); }}>
            <option value="">All payment states</option>{paymentStatuses.map((value) => <option key={value} value={value}>{value}</option>)}
          </select></label>
          <label>From date<input type="date" value={fromDate} onChange={(event) => { setFromDate(event.target.value); setPageIndex(0); }} /></label>
          <label>To date<input type="date" value={toDate} onChange={(event) => { setToDate(event.target.value); setPageIndex(0); }} /></label>
          <label>Sort by<select value={sort} onChange={(event) => { setSort(event.target.value); setPageIndex(0); }}>
            <option value="date_desc">Newest first</option><option value="date_asc">Oldest first</option>
            <option value="amount_desc">Highest amount</option><option value="amount_asc">Lowest amount</option>
          </select></label>
        </div>
        {loading ? <p className="loading-panel">Loading purchase history…</p> : sortedPurchases.length === 0 ? (
          <div className="empty-state"><strong>No purchases found.</strong><p>Adjust your filters or create a purchase draft.</p></div>
        ) : (
          <div className="table-scroll">
            <table><thead><tr><th>Purchase ID</th><th>Supplier / invoice</th><th>Purchase date</th><th>Products</th><th>Total qty</th><th>Amount</th><th>Payment</th><th>Receiving</th><th></th></tr></thead>
              <tbody>{sortedPurchases.map((row) => (
                <tr key={row.id}>
                  <td><Link className="table-link" to={`/purchases/${row.id}`}>#{row.id}</Link></td>
                  <td><strong>{row.supplierName ?? 'No supplier'}</strong><small>{row.invoiceNumber ?? 'No invoice number'}</small></td>
                  <td>{new Date(row.purchasedAt).toLocaleDateString()}</td>
                  <td>{row.itemCount}</td><td>{quantityFormat.format(row.totalQuantity)}</td>
                  <td>{money(row.totalAmount)}</td><td><span className="badge">{row.paymentStatus}</span></td>
                  <td><span className="badge">{row.status.replaceAll('_', ' ')}</span></td>
                  <td><Link className="text-link" to={`/purchases/${row.id}`}>Details</Link></td>
                </tr>
              ))}</tbody>
            </table>
          </div>
        )}
        <div className="pagination">
          <span>Page {(page?.number ?? 0) + 1} of {Math.max(page?.totalPages ?? 0, 1)}</span>
          <div><button className="button button-secondary" disabled={pageIndex === 0} onClick={() => setPageIndex(pageIndex - 1)}>Previous</button>
            <button className="button button-secondary" disabled={!page || pageIndex + 1 >= page.totalPages} onClick={() => setPageIndex(pageIndex + 1)}>Next</button></div>
        </div>
      </section>
    </section>
  );
}

function Metric({ label, value }: { label: string; value: string }) {
  return <article className="metric-card"><span>{label}</span><strong>{value}</strong></article>;
}
