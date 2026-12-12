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
  unit: string;
  purchasePrice: number | null;
  sellingPrice: number | null;
  lowStockThreshold: number;
  active: boolean;
  currentStock: number;
  lowStock: boolean;
}

export interface FestivalEvent {
  id: number;
  eventName: string;
  state: string | null;
  city: string | null;
  startDate: string;
  endDate: string;
  productIds: number[];
}

export interface FestivalEventRequest {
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

export interface PurchaseRequest {
  supplierId: number | null;
  purchasedAt: string;
  invoiceNumber: string | null;
  invoiceDate: string | null;
  paymentStatus: PaymentStatus;
  paymentMethod: string | null;
  notes: string | null;
  additionalCharges: number;
  items: { productId: number; quantity: number; unitCost: number; discountAmount: number; taxRate: number }[];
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

export function getDashboard(days = 30, signal?: AbortSignal): Promise<DashboardData> {
  return request(`/dashboard?days=${days}`, { signal });
}

export function getProducts(signal?: AbortSignal): Promise<Product[]> {
  return request('/products', { signal });
}

export function getFestivalEvents(signal?: AbortSignal): Promise<FestivalEvent[]> {
  return request('/festival-events', { signal });
}

export function saveFestivalEvent(input: FestivalEventRequest, id?: number): Promise<FestivalEvent> {
  return request(id ? `/festival-events/${id}` : '/festival-events', {
    method: id ? 'PUT' : 'POST', body: JSON.stringify(input),
  });
}

export function deleteFestivalEvent(id: number): Promise<void> {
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
  return request(`/notifications/${id}/read`, { method: 'PATCH' });
}

export function markAllNotificationsRead(): Promise<number> {
  return request<{ updatedCount: number }>('/notifications/read-all', { method: 'PATCH' })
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
