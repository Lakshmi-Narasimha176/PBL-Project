import { appConfig } from '../config/environment';

export interface ServiceHealth {
  status: string;
  service: string;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresAt: string;
  ownerName: string;
  ownerEmail: string;
  shopName: string;
}

export interface Product {
  id: number;
  name: string;
  sku: string | null;
  category: string | null;
  marketCommodity: string | null;
  unit: string;
  purchasePrice: number | null;
  sellingPrice: number | null;
  lowStockThreshold: number;
  active: boolean;
  currentStock: number;
  lowStock: boolean;
}

export interface ProductRequest {
  name: string;
  sku: string | null;
  category: string | null;
  unit: string;
  purchasePrice: number;
  sellingPrice: number | null;
  lowStockThreshold: number;
}

export interface Sale {
  id: number;
  soldAt: string;
  subtotal: number;
  discountAmount: number;
  taxRate: number;
  taxAmount: number;
  totalAmount: number;
  paymentMethod: string | null;
  items: { saleItemId?: number; productId: number; productName: string; lineNumber: number; quantity: number; unit: string; unitPrice: number; lineTotal: number }[];
}

export interface SaleRequest {
  items: { productId: number; quantity: number; unitPrice: number }[];
  discountAmount: number;
  taxRate: number;
  paymentMethod: string;
}

export interface SaleReturn {
  id: number; saleId: number; status: 'PENDING' | 'APPROVED' | 'REJECTED'; reason: string; createdAt: string;
  items: { saleItemId: number; productName: string; requestedQuantity: number; approvedQuantity: number | null;
    subtotalRefunded: number | null; discountReversed: number | null; taxReversed: number | null; refundAmount: number | null;
    allocations: { sourceAllocationId: number; inventoryBatchId: number | null; quantity: number; unitCost: number | null;
      disposition: 'RESTOCKED' | 'QUARANTINED'; quarantineReason: string | null }[] }[];
  refund: { id: number; amount: number; paymentMethod: string; status: 'PENDING' | 'SETTLED' | 'FAILED'; reason: string; failureReason: string | null;
    externalReference: string | null; createdAt: string; settledAt: string | null } | null;
}

export interface AiInventoryRisk {
  product_id: number; product_name: string; sku: string | null; unit: string; current_stock: number;
  low_stock_threshold: number; risk_type: string; stock_coverage_days: number | null;
  forecast_demand: number | null; reason: string; confidence: string; data_sufficiency: string;
  predicted_stockout_date: string | null; movement_status: string; excess_quantity: number | null;
  expiry_risk_quantity: number; estimated_wastage_cost: number | null; expiry_risks: Record<string, unknown>[];
  actionable_alerts: string[]; capi_risk_cost: number | null;
}
export interface AiInventoryInsights {
  analyzed_at: string; product_count: number; low_stock_count: number; out_of_stock_count: number; risks: AiInventoryRisk[];
}
export interface AiProcurementRecommendation {
  opportunity?: { status: 'consider_early_purchase' | 'review' | 'no_signal'; confidence: 'low' | 'medium';
    reported_regions: string[]; producing_regions: string[]; local_observed_change_percent: number | null; estimated_transmission_days: number | null;
    stock_coverage_days: number | null; supplier_lead_days: number | null; evidence: string[]; limitations: string[] } | null;
  news_signals?: { headline: string; url: string; source: string; published_at: string; retrieved_at: string;
    category: string; region: string; relevance_score: number; local_match: boolean }[];
  product_id: number; recommendation_type: string; current_stock: number; forecast_demand: number | null;
  suggested_quantity: number | null; reason: string; confidence: string; data_sufficiency: string;
  model_or_rule: string; expected_cost: number | null; stock_coverage_days: number | null;
    capi_objective_value: number | null; suggested_market: string | null; market_area_fallback: boolean;
    market_area_fallback_reason: string | null; suggested_supplier_id: number | null;
  suggested_supplier: string | null; supplier_quote_price: number | null; supplier_lead_time_days: number | null;
  supplier_quote_valid_until: string | null; supplier_reliability_score: number | null;
  supplier_reliability_sample_size: number | null; supplier_average_actual_delivery_days?: number | null;
  supplier_delivery_duration_sample_size?: number | null; forecast_model: string | null;
  forecast_validation_wape: number | null; forecast_validation_bias: number | null;
}
export interface AiProcurementInsights {
  analyzed_at: string; recommendations: AiProcurementRecommendation[];
}

export interface ProductFestivalEvent {
  id: number;
  eventName: string;
  state: string | null;
  city: string | null;
  startDate: string;
  endDate: string;
  productIds: number[];
  automaticallyImported?: boolean;
  suggestedProducts?: string[];
  sourceName?: string | null;
  requiresProductReview?: boolean;
  suggestedProductIds?: number[];
}

export interface ProductFestivalEventRequest {
  eventName: string;
  state?: string;
  city?: string;
  startDate: string;
  endDate: string;
  productIds: number[];
}

export interface FestivalProductSignal {
  productId: number;
  productName: string;
  normalDailyQuantity: number | null;
  eventDailyQuantity: number | null;
  demandChangePercent: number | null;
  direction: 'INCREASE' | 'DECREASE' | 'STABLE' | 'INSUFFICIENT_HISTORY';
  historicalOccurrencesUsed: number;
  confidence: 'high' | 'medium' | 'low';
  suggestedAdditionalQuantity: number | null;
  explanation: string;
}

export interface FestivalAnalysis {
  eventId: number;
  eventName: string;
  startDate: string;
  endDate: string;
  historicalOccurrencesUsed: number;
  dataSufficiency: 'SUFFICIENT' | 'INSUFFICIENT_HISTORY';
  products: FestivalProductSignal[];
}

export interface Supplier {
  id: number;
  name: string;
  contactPerson: string | null;
  phoneNumber: string | null;
  emailAddress: string | null;
  fullAddress: string | null;
  city: string | null;
  state: string | null;
  pinCode: string | null;
  productsSupplied: string | null;
  paymentTerms: string | null;
  additionalNotes: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface SupplierRequest {
  name: string;
  contactPerson?: string;
  phoneNumber?: string;
  emailAddress?: string;
  fullAddress?: string;
  city?: string;
  state?: string;
  pinCode?: string;
  productsSupplied?: string;
  paymentTerms?: string;
  additionalNotes?: string;
  active: boolean;
}

export interface SupplierQuote {
  id: number; supplierId: number; supplierName: string; supplierActive: boolean;
  productId: number; productName: string; unit: string; unitPrice: number;
  availableQuantity: number; leadTimeDays: number; quoteDate: string; validUntil: string | null;
  stale: boolean; completeDeliveryRate: number | null; reliabilitySampleSize: number | null; reliabilityBasis: string | null;
  averageActualDeliveryDays: number | null; deliveryDurationSampleSize: number | null;
}
export interface SupplierQuoteRequest {
  supplierId: number; productId: number; unitPrice: number; availableQuantity: number;
  leadTimeDays: number; quoteDate: string; validUntil: string | null;
}

export interface ShopProfile {
  ownerId: number;
  ownerName: string;
  emailAddress: string;
  shopId: number;
  shopName: string;
  phoneNumber: string | null;
  shopCategory: string | null;
  fullAddress: string;
  city: string | null;
  state: string | null;
  pinCode: string | null;
  marketArea: string | null;
  timezone: string;
}

export interface ShopProfileRequest {
  ownerName: string;
  emailAddress: string;
  shopName: string;
  phoneNumber: string;
  shopCategory: string;
  fullAddress: string;
  city: string;
  state: string;
  pinCode: string;
  marketArea: string;
  timezone: string;
}

export interface FestivalEvent {
  id: number; name: string; startDate: string; endDate: string;
  demandUplift: number; notes: string | null; createdAt: string; updatedAt: string;
  eventName?: string; city?: string | null; state?: string | null;
}
export interface MarketPrice {
  id: number; commodity: string; marketArea: string; marketName: string; price: number; unit: string;
  priceDate: string; source: string; sourceTimestamp: string; stale: boolean;
  changeFromPrevious: number | null; changePercent: number | null;
}

export interface MarketLocation {
  marketArea: string;
  marketName: string;
  latestPriceDate: string;
  source: string;
  stale: boolean;
  localityMatch: 'SAME_LOCALITY' | 'SAME_CITY' | 'SAME_STATE' | 'OTHER_AREA' | 'UNKNOWN';
}

export interface MarketProviderStatus {
  provider: string;
  status: string;
  configured: boolean;
  lastAttemptAt: string | null;
  lastSuccessAt: string | null;
  nextScheduledAttemptAt: string | null;
  latestObservationDate: string | null;
  lastDiagnostic: string | null;
}

export interface Notification {
  id: number;
  type: string;
  title: string;
  message: string;
  severity: 'INFO' | 'INFORMATION' | 'SUCCESS' | 'WARNING' | 'CRITICAL';
  relatedEntityType: string | null;
  relatedEntityId: number | null;
  createdAt: string;
  readAt: string | null;
  resolvedAt: string | null;
}

export type PurchaseStatus = 'DRAFT' | 'ORDERED' | 'PARTIALLY_RECEIVED' | 'RECEIVED' | 'CANCELLED';
export type PaymentStatus = 'UNPAID' | 'PARTIAL' | 'PAID';

export interface PurchaseSummary {
  id: number;
  supplierName: string | null;
  invoiceNumber: string | null;
  purchasedAt: string;
  itemCount: number;
  totalQuantity: number;
  totalAmount: number;
  paymentStatus: PaymentStatus;
  status: PurchaseStatus;
}

export interface PurchaseItem {
  suggestedBatchNumber?: string | null;
  suggestedExpiryDate?: string | null;
  id: number;
  productId: number;
  productName: string;
  sku: string | null;
  lineNumber: number;
  quantity: number;
  receivedQuantity: number;
  remainingQuantity: number;
  unit: string;
  unitCost: number;
  discountAmount: number;
  taxRate: number;
  taxAmount: number;
  lineTotal: number;
  stockMovements: { movementId: number; quantityAdded: number; recordedAt: string }[];
}

export interface Purchase {
  id: number;
  supplierId: number | null;
  supplierName: string | null;
  purchasedAt: string;
  invoiceNumber: string | null;
  invoiceDate: string | null;
  paymentStatus: PaymentStatus;
  paymentMethod: string | null;
  notes: string | null;
  status: PurchaseStatus;
  subtotal: number;
  discountAmount: number;
  taxAmount: number;
  additionalCharges: number;
  totalAmount: number;
  items: PurchaseItem[];
  createdAt: string;
  updatedAt: string;
  invoiceDocumentAttached: boolean;
}

export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export interface DashboardData {
  inventory: {
    totalProducts: number;
    totalAvailableStock: number;
    purchaseCostInventoryValue: number;
    sellingPricePotentialValue: number;
    lowStockProducts: number;
    outOfStockProducts: number;
    productsWithoutPurchaseCost: number;
    stockByUnit: { unit: string; quantity: number }[];
  };
  sales: {
    todaySales: number;
    todayTransactions: number;
    monthlySales: number;
    averageTransactionValue: number;
    previousMonthSales: number;
  };
  purchases: {
    todayAmount: number;
    monthlyAmount: number;
    totalAmount: number;
    invoiceCount: number;
    pendingReceipts: number;
    unpaidInvoices: number;
    recentlyReceived: { id: number; supplierName: string | null; amount: number; purchasedAt: string; status: string }[];
  };
  lowStock: {
    productId: number;
    name: string;
    sku: string | null;
    availableQuantity: number;
    threshold: number;
    outOfStock: boolean;
    suggestedReplenishment: number;
  }[];
  recentTransactions: {
    id: number;
    type: 'SALE' | 'PURCHASE';
    occurredAt: string;
    itemSummary: string;
    quantity: number;
    amount: number;
    status: string;
  }[];
  alerts: { id: string; severity: string; title: string; detail: string; action: string; target: string }[];
  summary: { salesInsight: string; inventoryInsight: string; purchaseInsight: string; bestSellerInsight: string };
  salesTrend: { date: string; amount: number; transactions: number }[];
  purchaseTrend: { date: string; amount: number; transactions: number }[];
  topSellingProducts: {
    productId: number;
    name: string;
    sku: string | null;
    quantitySold: number;
    salesAmount: number;
  }[];
  inventoryByCategory: { category: string; productCount: number }[];
}

export interface ReportDaily {
  date: string;
  amount: number;
  count: number;
}

export interface ReportsData {
  from: string;
  to: string;
  sales: {
    revenue: number;
    transactionCount: number;
    byDay: ReportDaily[];
    byPaymentMethod: { method: string; amount: number; count: number }[];
    bestSellers: { productId: number; name: string; sku: string | null; quantity: number; revenue: number }[];
  };
  purchases: {
    expenditure: number;
    purchaseCount: number;
    byDay: ReportDaily[];
    bySupplier: { supplier: string; amount: number; count: number }[];
  };
  costOfGoodsSoldAvailable: boolean;
  profitUnavailableReason: string | null;
}

export interface PurchaseRequest {
  supplierId: number | null;
  purchasedAt: string;
  invoiceNumber: string | null;
  invoiceDate: string | null;
  paymentStatus: PaymentStatus;
  paymentMethod: string | null;
  notes: string | null;
  additionalCharges: number;
  items: { productId: number; quantity: number; unitCost: number; discountAmount: number; taxRate: number; suggestedBatchNumber?: string; suggestedExpiryDate?: string }[];
}

export interface InvoiceProcessRequest {
  supplierId: number | null; purchasedAt: string; invoiceNumber: string | null; invoiceDate: string | null;
  paymentStatus: PaymentStatus; paymentMethod: string | null; notes: string | null; additionalCharges: number;
  items: { productId: number | null; productName?: string; unit?: string; quantity: number; unitCost: number;
    discountAmount: number; taxRate: number; suggestedBatchNumber?: string; suggestedExpiryDate?: string }[];
}

function authHeaders(): HeadersInit {
  const token = sessionStorage.getItem('smartstock.accessToken');
  return token ? { Authorization: `Bearer ${token}` } : {};
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const hadToken = sessionStorage.getItem('smartstock.accessToken') !== null;
  const headers = new Headers({ Accept: 'application/json', ...authHeaders(), ...init?.headers });
  if (init?.body && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json');
  const response = await fetch(`${appConfig.apiBaseUrl}${path}`, { ...init, headers });
  if (!response.ok) {
    // Keep diagnostics useful for identifying secondary page requests without ever logging headers or bodies.
    console.warn('[SmartStock API] request failed', {
      method: (init?.method ?? 'GET').toUpperCase(),
      path: path.split('?')[0],
      status: response.status,
      failureComponent: 'browser-api-response',
    });
    if (response.status === 401 && hadToken) {
      sessionStorage.removeItem('smartstock.accessToken');
      sessionStorage.removeItem('smartstock.shopName');
      window.dispatchEvent(new Event('smartstock:unauthorized'));
    }
    const body = await response.json().catch(() => null) as { detail?: string } | null;
    const detail = body?.detail;
    if (detail) throw new Error(detail);
    if (response.status === 503) {
      throw new Error('AI/analytics is temporarily unavailable. Check that Spring Boot and connected services (including FastAPI) are running, then retry.');
    }
    throw new Error(`Request failed (${response.status})`);
  }
  if (response.status === 204) return undefined as T;
  return response.json() as Promise<T>;
}

export async function getBackendHealth(signal?: AbortSignal): Promise<ServiceHealth> {
  const response = await fetch(`${appConfig.apiBaseUrl}/health`, {
    headers: { Accept: 'application/json' },
    signal,
  });
  if (!response.ok) throw new Error('Backend health check failed');
  return response.json() as Promise<ServiceHealth>;
}

export function loginWithGoogle(idToken: string): Promise<AuthResponse> { return request('/auth/google', { method: 'POST', body: JSON.stringify({ idToken }) }); }

export function login(email: string, password: string): Promise<AuthResponse> {
  return request('/auth/login', { method: 'POST', body: JSON.stringify({ email, password }) });
}

export function registerOwner(input: {
  shopName: string;
  shopLocation: string;
  ownerName: string;
  email: string;
  password: string;
  passwordConfirmation: string;
}): Promise<AuthResponse> {
  return request('/auth/register', { method: 'POST', body: JSON.stringify(input) });
}

export function getShopProfile(signal?: AbortSignal): Promise<ShopProfile> {
  return request('/shop-profile', { signal });
}

export function updateShopProfile(input: ShopProfileRequest): Promise<ShopProfile> {
  return request('/shop-profile', { method: 'PUT', body: JSON.stringify(input) });
}
export function detectShopLocation(): Promise<ShopProfile> { return request('/shop-profile/detect-location', { method:'POST' }); }

export function getFestivalEvents(signal?: AbortSignal): Promise<FestivalEvent[]> { return request('/festivals', { signal }); }
export function saveFestivalEvent(input: Omit<FestivalEvent, 'id' | 'createdAt' | 'updatedAt'>, id?: number): Promise<FestivalEvent> {
  return request(id ? `/festivals/${id}` : '/festivals', { method: id ? 'PUT' : 'POST', body: JSON.stringify(input) });
}
export function deleteFestivalEvent(id: number): Promise<void> { return request(`/festivals/${id}`, { method: 'DELETE' }); }
export function getMarketPrices(commodity: string, marketArea: string, from?: string, to?: string, signal?: AbortSignal): Promise<MarketPrice[]> {
  const query = new URLSearchParams({ commodity, marketArea }); if (from) query.set('from', from); if (to) query.set('to', to);
  return request(`/market-prices?${query.toString()}`, { signal });
}
export function getMarketLocations(commodity: string, signal?: AbortSignal): Promise<MarketLocation[]> {
  return request(`/market-prices/locations?${new URLSearchParams({ commodity })}`, { signal });
}
export function getMarketProviders(signal?: AbortSignal): Promise<MarketProviderStatus[]> {
  return request('/market-prices/providers', { signal });
}
export function createMarketPrice(input: Omit<MarketPrice, 'id'|'sourceTimestamp'|'stale'|'changeFromPrevious'|'changePercent'>): Promise<MarketPrice> {
  return request('/market-prices', { method: 'POST', body: JSON.stringify(input) });
}
export async function importMarketPriceCsv(file: File): Promise<number> {
  const form = new FormData(); form.append('file', file);
  const token = sessionStorage.getItem('smartstock.accessToken');
  const response = await fetch(`${appConfig.apiBaseUrl}/market-prices/import`, { method:'POST', headers: token ? { Authorization:`Bearer ${token}` } : {}, body:form });
  if (!response.ok) throw new Error(`Import failed (${response.status})`);
  return (await response.json() as { importedCount:number }).importedCount;
}
export function syncAgmarknet(state: string, district: string, commodity: string): Promise<number> {
  const query=new URLSearchParams({state,district,commodity});
  return request<{importedCount:number}>(`/market-prices/sync-agmarknet?${query.toString()}`,{method:'POST'}).then(r=>r.importedCount);
}

export function getDashboard(days = 30, signal?: AbortSignal): Promise<DashboardData> {
  return request(`/dashboard?days=${days}`, { signal });
}

export function getReports(from: string, to: string, signal?: AbortSignal): Promise<ReportsData> {
  const params = new URLSearchParams({ from, to });
  return request(`/reports?${params.toString()}`, { signal });
}

export function getProducts(signal?: AbortSignal, search?: string): Promise<Product[]> {
  const query = search?.trim() ? `?${new URLSearchParams({ search: search.trim() })}` : '';
  return request(`/products${query}`, { signal });
}

export function createProduct(input: ProductRequest & { openingStock: number }): Promise<Product> {
  return request('/products', { method: 'POST', body: JSON.stringify(input) });
}

export function updateProduct(id: number, input: ProductRequest): Promise<Product> {
  return request(`/products/${id}`, { method: 'PUT', body: JSON.stringify(input) });
}

export function deactivateProduct(id: number): Promise<Product> {
  return request(`/products/${id}/deactivate`, { method: 'PATCH' });
}

export function adjustProductStock(id: number, quantityDelta: number, reason: string): Promise<unknown> {
  return request(`/inventory/products/${id}/adjustments`, {
    method: 'POST', body: JSON.stringify({ quantityDelta, reason }),
  });
}

export function createSale(input: SaleRequest): Promise<Sale> {
  return request('/sales', { method: 'POST', body: JSON.stringify(input) });
}

export function getSales(page = 0, size = 20, signal?: AbortSignal): Promise<Page<Sale>> {
  return request(`/sales?page=${page}&size=${size}`, { signal });
}

export function getSaleReturns(saleId: number, signal?: AbortSignal): Promise<SaleReturn[]> {
  return request(`/sales/${saleId}/returns`, { signal });
}
export function requestSaleReturn(saleId: number, input: { reason: string; items: { saleItemId: number; quantity: number }[] }): Promise<SaleReturn> {
  return request(`/sales/${saleId}/returns`, { method: 'POST', headers: { 'Idempotency-Key': crypto.randomUUID() }, body: JSON.stringify(input) });
}
export function approveSaleReturn(returnId: number, input: { paymentMethod: string; items: { saleItemId: number; approvedQuantity: number; restockQuantity: number }[] }): Promise<SaleReturn> {
  return request(`/sales/returns/${returnId}/approve`, { method: 'POST', headers: { 'Idempotency-Key': crypto.randomUUID() }, body: JSON.stringify(input) });
}
export function rejectSaleReturn(returnId: number, reason: string): Promise<SaleReturn> {
  return request(`/sales/returns/${returnId}/reject`, { method: 'POST', body: JSON.stringify({ reason }) });
}
export function settleSaleRefund(refundId: number, externalReference: string): Promise<SaleReturn['refund']> {
  return request(`/sales/refunds/${refundId}/settle`, { method: 'POST', headers: { 'Idempotency-Key': crypto.randomUUID() }, body: JSON.stringify({ externalReference: externalReference || null }) });
}
export function failSaleRefund(refundId: number, reason: string): Promise<SaleReturn['refund']> {
  return request(`/sales/refunds/${refundId}/fail`, { method: 'POST', body: JSON.stringify({ reason }) });
}

export function getAiInventoryInsights(signal?: AbortSignal): Promise<AiInventoryInsights> {
  return request('/ai/inventory-insights', { signal });
}

export function getAiProcurementInsights(input: {
  leadTimeDays: number; horizonDays: number; availableBudget: number | null; marketArea: string | null;
}, signal?: AbortSignal): Promise<AiProcurementInsights> {
  return request('/ai/procurement-recommendations', { method: 'POST', body: JSON.stringify(input), signal });
}

export function mapProductMarketCommodity(productId: number, commodity: string): Promise<Product> {
  return request(`/products/${productId}/market-commodity`, { method: 'PUT', body: JSON.stringify({ commodity: commodity.trim() || null }) });
}

export function syncProductFestivalEvents(): Promise<{ importedCount: number }> { return request('/festivals/sync', { method: 'POST' }); }

export function getProductFestivalEvents(signal?: AbortSignal): Promise<ProductFestivalEvent[]> {
  return request('/festival-events', { signal });
}

export function saveProductFestivalEvent(input: ProductFestivalEventRequest, id?: number): Promise<ProductFestivalEvent> {
  return request(id ? `/festival-events/${id}` : '/festival-events', {
    method: id ? 'PUT' : 'POST', body: JSON.stringify(input),
  });
}

export function deleteProductFestivalEvent(id: number): Promise<void> {
  return request(`/festival-events/${id}`, { method: 'DELETE' });
}

export function analyzeFestivalEvent(id: number, signal?: AbortSignal): Promise<FestivalAnalysis> {
  return request(`/festival-events/${id}/analysis`, { signal });
}

export function getSuppliers(filters: { search?: string; active?: boolean } = {}, signal?: AbortSignal): Promise<Supplier[]> {
  const params = new URLSearchParams();
  if (filters.search) params.set('search', filters.search);
  if (filters.active !== undefined) params.set('active', String(filters.active));
  return request(`/suppliers${params.size ? `?${params.toString()}` : ''}`, { signal });
}

export function getSupplier(id: number, signal?: AbortSignal): Promise<Supplier> {
  return request(`/suppliers/${id}`, { signal });
}

export function createSupplier(input: SupplierRequest | string): Promise<Supplier> {
  const body = typeof input === 'string' ? { name: input, active: true } : input;
  return request('/suppliers', { method: 'POST', body: JSON.stringify(body) });
}

export function updateSupplier(id: number, input: SupplierRequest): Promise<Supplier> {
  return request(`/suppliers/${id}`, { method: 'PUT', body: JSON.stringify(input) });
}

export function setSupplierActive(id: number, active: boolean): Promise<Supplier> {
  return request(`/suppliers/${id}/status`, { method: 'PATCH', body: JSON.stringify({ active }) });
}

export function getSupplierPurchases(id: number, page = 0, signal?: AbortSignal): Promise<Page<PurchaseSummary>> {
  return request(`/suppliers/${id}/purchases?page=${page}&size=20`, { signal });
}

export function getSupplierQuotes(productId?: number, signal?: AbortSignal): Promise<SupplierQuote[]> {
  const query = productId === undefined ? '' : `?productId=${productId}`;
  return request(`/supplier-quotes${query}`, { signal });
}
export function createSupplierQuote(input: SupplierQuoteRequest): Promise<SupplierQuote> {
  return request('/supplier-quotes', { method: 'POST', body: JSON.stringify(input) });
}

export function getNotifications(filters: { type?: string; severity?: string; read?: boolean; search?: string; page?: number } = {}, signal?: AbortSignal): Promise<Page<Notification>> {
  const params = new URLSearchParams({ page: String(filters.page ?? 0), size: '20' });
  if (filters.type) params.set('type', filters.type);
  if (filters.severity) params.set('severity', filters.severity);
  if (filters.read !== undefined) params.set('read', String(filters.read));
  if (filters.search) params.set('search', filters.search);
  return request(`/notifications?${params.toString()}`, { signal });
}

export function getUnreadNotificationCount(signal?: AbortSignal): Promise<number> {
  return request<{ unreadCount: number }>('/notifications/unread-count', { signal })
    .then((result) => result.unreadCount);
}

export function markNotificationRead(id: number): Promise<Notification> {
  return request(`/notifications/${id}/read`, { method: 'POST' });
}

export function markAllNotificationsRead(): Promise<number> {
  return request<{ updatedCount: number }>('/notifications/read-all', { method: 'POST' })
    .then((result) => result.updatedCount);
}

export function deleteNotification(id: number): Promise<void> {
  return request(`/notifications/${id}`, { method: 'DELETE' });
}

export function clearReadNotifications(): Promise<number> {
  return request<{ deletedCount: number }>('/notifications/read', { method: 'DELETE' })
    .then((result) => result.deletedCount);
}

export function getPurchases(
  filters: { search?: string; status?: string; paymentStatus?: string; from?: string; to?: string; page?: number; sort?: string },
  signal?: AbortSignal,
): Promise<Page<PurchaseSummary>> {
  const params = new URLSearchParams({ size: '20', page: String(filters.page ?? 0) });
  Object.entries(filters).forEach(([key, value]) => {
    if (value !== undefined && value !== '') params.set(key, String(value));
  });
  return request(`/purchases?${params.toString()}`, { signal });
}

export function getPurchase(id: number, signal?: AbortSignal): Promise<Purchase> {
  return request(`/purchases/${id}`, { signal });
}

export function savePurchase(input: PurchaseRequest, id?: number): Promise<Purchase> {
  return request(id ? `/purchases/${id}` : '/purchases', {
    method: id ? 'PUT' : 'POST',
    body: JSON.stringify(input),
  });
}

export async function uploadPurchaseInvoice(id: number, file: File): Promise<void> {
  const form=new FormData(); form.append('file',file); const token=sessionStorage.getItem('smartstock.accessToken');
  const response=await fetch(`${appConfig.apiBaseUrl}/purchases/${id}/invoice`,{method:'POST',headers:token?{Authorization:`Bearer ${token}`}:{},body:form});
  if(!response.ok){const body=await response.json().catch(()=>null) as {detail?:string}|null;throw new Error(body?.detail??`Invoice upload failed (${response.status})`);}
}

export async function processPurchaseInvoice(input: InvoiceProcessRequest, file: File): Promise<Purchase> {
  const form = new FormData();
  form.append('request', new Blob([JSON.stringify(input)], { type: 'application/json' }));
  form.append('file', file);
  const token = sessionStorage.getItem('smartstock.accessToken');
  const response = await fetch(`${appConfig.apiBaseUrl}/purchases/invoice-process`, {
    method: 'POST', headers: token ? { Authorization: `Bearer ${token}` } : {}, body: form,
  });
  if (!response.ok) {
    const body = await response.json().catch(() => null) as { detail?: string } | null;
    throw new Error(body?.detail ?? `Invoice processing failed (${response.status})`);
  }
  return response.json() as Promise<Purchase>;
}

export async function getPurchaseInvoiceFile(id:number):Promise<Blob>{
  const token=sessionStorage.getItem('smartstock.accessToken');const response=await fetch(`${appConfig.apiBaseUrl}/purchases/${id}/invoice`,{headers:token?{Authorization:`Bearer ${token}`}:{}});
  if(!response.ok){const body=await response.json().catch(()=>null) as {detail?:string}|null;throw new Error(body?.detail??`Invoice download failed (${response.status})`);}return response.blob();
}

export function orderPurchase(id: number): Promise<Purchase> {
  return request(`/purchases/${id}/order`, { method: 'POST' });
}

export function receivePurchase(
  id: number,
  items: { purchaseItemId: number; receivedQuantity: number; batchNumber?: string; expiryDate?: string }[],
): Promise<Purchase> {
  return request(`/purchases/${id}/receive`, { method: 'POST', body: JSON.stringify({ items }) });
}

export function cancelPurchase(id: number): Promise<Purchase> {
  return request(`/purchases/${id}/cancel`, { method: 'POST' });
}

export function updatePurchasePayment(id: number, paymentStatus: PaymentStatus, paymentMethod: string): Promise<Purchase> {
  return request(`/purchases/${id}/payment`, {
    method: 'PATCH',
    body: JSON.stringify({ paymentStatus, paymentMethod }),
  });
}
