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
  items: { productId: number; productName: string; lineNumber: number; quantity: number; unit: string; unitPrice: number; lineTotal: number }[];
}

export interface SaleRequest {
  items: { productId: number; quantity: number; unitPrice: number }[];
  discountAmount: number;
  taxRate: number;
  paymentMethod: string;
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
  product_id: number; recommendation_type: string; current_stock: number; forecast_demand: number | null;
  suggested_quantity: number | null; reason: string; confidence: string; data_sufficiency: string;
  model_or_rule: string; expected_cost: number | null; stock_coverage_days: number | null;
    capi_objective_value: number | null; suggested_market: string | null; market_area_fallback: boolean;
    market_area_fallback_reason: string | null; suggested_supplier_id: number | null;
  suggested_supplier: string | null; supplier_quote_price: number | null; supplier_lead_time_days: number | null;
  supplier_quote_valid_until: string | null; supplier_reliability_score: number | null;
  supplier_reliability_sample_size: number | null; forecast_model: string | null;
  forecast_validation_wape: number | null; forecast_validation_bias: number | null;
  evaluation_metrics?: Record<string, number | null> | null;
}
export interface AiProcurementInsights {
  analyzed_at: string; recommendations: AiProcurementRecommendation[];
}

export interface FestivalRecommendedProduct {
  name: string;
  category: string;
  reason: string;
  inShop: boolean;
}

export interface ProductFestivalEvent {
  id: number;
  eventName: string;
  state: string | null;
  city: string | null;
  startDate: string;
  endDate: string;
  productIds: number[];
  sourceName?: string | null;
  regionalName?: string | null;
  dateStatus?: string;
  dateConfidence?: 'HIGH' | 'MEDIUM' | 'LOW' | 'UNRATED';
  dateTentative?: boolean;
  dateScope?: string;
  calendarDateNotes?: string | null;
  requiresProductReview?: boolean;
  suggestedProductIds?: number[];
  recommendedProducts?: FestivalRecommendedProduct[];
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
  state?: string | null; currency?: string | null; minPrice?: number | null; maxPrice?: number | null;
}

export interface MarketLocation {
  marketArea: string;
  marketName: string;
  latestPriceDate: string;
  source: string;
  stale: boolean;
  localityMatch: 'SAME_LOCALITY' | 'SAME_CITY' | 'SAME_STATE' | 'OTHER_AREA' | 'UNKNOWN';
}

export interface ProductMarketPrice {
  productId: number; productName: string; category: string | null; unit: string;
  mappedCommodity: string | null; status: 'LOCAL_PRICE' | 'STATE_ALTERNATIVE' | 'OTHER_AREA_ALTERNATIVE' | 'NO_OBSERVATION' | 'UNMAPPED';
  localityMatch: string; marketName: string | null; marketArea: string | null; state: string | null;
  priceType: string; modalPrice: number | null; minPrice: number | null; maxPrice: number | null;
  sourceUnit: string | null; currency: string | null;
  normalizedModalPrice: number | null; normalizedMinPrice: number | null; normalizedMaxPrice: number | null;
  normalizedUnit: string | null; observationDate: string | null; source: string | null;
  sourceTimestamp: string | null; stale: boolean;
}

export interface WebMarketPriceCitation {
  title: string;
  url: string;
}

export interface WebMarketPrice {
  productId: number;
  productName: string;
  matchedProductName: string | null;
  packSize: string | null;
  price: number | null;
  currency: string;
  unit: string;
  priceType: string;
  sourceName: string | null;
  observedDate: string | null;
  retrievedAt: string;
  verificationStatus: 'VERIFIED_WEB_SOURCE' | 'CACHED_WEB_SOURCE' | 'ESTIMATE_UNVERIFIED' | 'UNAVAILABLE' | 'UNCONFIGURED' | 'AUTH_FAILED' | 'RATE_LIMITED' | 'CIRCUIT_OPEN' | 'BAD_REQUEST' | 'MODEL_NOT_FOUND';
  freshnessStatus?: 'LIVE_FEED' | 'RECENT' | 'DAILY_MARKET' | 'HISTORICAL' | 'ESTIMATE_UNVERIFIED' | 'CACHED' | 'STALE' | 'UNAVAILABLE';
  notes: string | null;
  citations: WebMarketPriceCitation[];
}

export interface IntradaySupplierQuotePoint {
  supplierId: number;
  supplierName: string;
  unitPrice: number;
  unit: string;
  currency: string;
  leadTimeDays: number | null;
  quoteDate: string;
  validUntil: string | null;
  stale: boolean;
  freshnessStatus: string;
}

export interface IntradayMarketObservationPoint {
  marketName: string;
  marketArea: string;
  state: string | null;
  price: number;
  normalizedPrice: number | null;
  unit: string;
  normalizedUnit: string | null;
  currency: string;
  observationDate: string;
  retrievedAt: string;
  source: string;
  verificationStatus: string;
  freshnessStatus: string;
}

export interface IntradayPriceComparison {
  productId: number;
  productName: string;
  unit: string;
  mappedCommodity: string | null;
  freshnessStatus: string;
  lowestVerifiedPrice: number | null;
  highestVerifiedPrice: number | null;
  potentialSavingsPerUnit: number | null;
  priceChangePercent: number | null;
  supplierQuotes: IntradaySupplierQuotePoint[];
  marketObservations: IntradayMarketObservationPoint[];
}

export interface MarketProviderStatus {
  provider: string; status: string; configured: boolean; lastAttemptAt: string | null;
  lastSuccessAt: string | null; nextScheduledAttemptAt: string | null;
  latestObservationDate: string | null; lastDiagnostic: string | null;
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
  suggestedBatchNumber?: string | null;
  suggestedExpiryDate?: string | null;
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
  items: { productId: number; quantity: number; unitCost: number; discountAmount: number; taxRate: number;
    suggestedBatchNumber?: string; suggestedExpiryDate?: string }[];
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
    if (response.status === 401 && hadToken) {
      sessionStorage.removeItem('smartstock.accessToken');
      sessionStorage.removeItem('smartstock.shopName');
      window.dispatchEvent(new Event('smartstock:unauthorized'));
    }
    const body = await response.json().catch(() => null) as { detail?: string } | null;
    if (!body?.detail && response.status === 503) {
      throw new Error('AI/analytics service is not reachable (503). Start the Python AI service (uvicorn on port 8000) and the Spring Boot backend, then retry.');
    }
    throw new Error(body?.detail ?? `Request failed (${response.status})`);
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
export function getMarketProviderStatuses(signal?: AbortSignal): Promise<MarketProviderStatus[]> {
  return request('/market-prices/providers', { signal });
}
export function createMarketPrice(input: Omit<MarketPrice, 'id'|'sourceTimestamp'|'stale'|'changeFromPrevious'|'changePercent'|'state'|'currency'|'minPrice'|'maxPrice'>): Promise<MarketPrice> {
  return request('/market-prices', { method: 'POST', body: JSON.stringify(input) });
}
export function syncAllMarketSources(): Promise<{ agmarknetImported: number; cedaImported: number; providerNotes: string[] }> {
  return request('/market-prices/sync-all', { method: 'POST' });
}
export function getProductWiseMarketPrices(search?: string, signal?: AbortSignal): Promise<ProductMarketPrice[]> {
  const query = search?.trim() ? `?${new URLSearchParams({ search: search.trim() })}` : '';
  return request(`/market-prices/product-prices${query}`, { signal });
}
export function lookupWebMarketPrice(productId: number, signal?: AbortSignal): Promise<WebMarketPrice> {
  return request(`/market-prices/web-price?${new URLSearchParams({ productId: String(productId) })}`, { signal });
}
export function getIntradayPriceComparison(productId: number, signal?: AbortSignal): Promise<IntradayPriceComparison> {
  return request(`/market-prices/intraday-comparison?${new URLSearchParams({ productId: String(productId) })}`, { signal });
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

export function getProductFestivalEvents(signal?: AbortSignal): Promise<ProductFestivalEvent[]> {
  return request('/festival-events', { signal });
}

export function syncProductFestivalEvents(): Promise<{ importedCount: number }> {
  return request('/festival-events/sync', { method: 'POST' });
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
