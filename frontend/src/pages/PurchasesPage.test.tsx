import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import type { Purchase } from '../api/client';
import * as api from '../api/client';
import { PurchasesPage } from './PurchasesPage';

vi.mock('../api/client', () => ({
  cancelPurchase: vi.fn(),
  createSupplier: vi.fn(),
  getDashboard: vi.fn(),
  getProducts: vi.fn(),
  getPurchase: vi.fn(),
  getPurchases: vi.fn(),
  getSuppliers: vi.fn(),
  orderPurchase: vi.fn(),
  receivePurchase: vi.fn(),
  savePurchase: vi.fn(),
  updatePurchasePayment: vi.fn(),
}));

const draft: Purchase = {
  id: 42,
  supplierId: null,
  supplierName: null,
  purchasedAt: '2026-12-05T10:00:00Z',
  invoiceNumber: 'INV-42',
  invoiceDate: null,
  paymentStatus: 'UNPAID',
  paymentMethod: null,
  notes: null,
  status: 'DRAFT',
  subtotal: 10,
  discountAmount: 0,
  taxAmount: 0,
  additionalCharges: 0,
  totalAmount: 10,
  invoiceDocumentAttached: false,
  items: [{
    id: 7,
    productId: 3,
    productName: 'Rice',
    sku: 'RICE-3',
    lineNumber: 1,
    quantity: 2,
    receivedQuantity: 0,
    remainingQuantity: 2,
    unit: 'kg',
    unitCost: 5,
    discountAmount: 0,
    taxRate: 0,
    taxAmount: 0,
    lineTotal: 10,
    stockMovements: [],
  }],
  createdAt: '2026-12-05T10:00:00Z',
  updatedAt: '2026-12-05T10:00:00Z',
};

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(api.getProducts).mockResolvedValue([]);
  vi.mocked(api.getSuppliers).mockResolvedValue([]);
  vi.mocked(api.getDashboard).mockResolvedValue({ purchases: { recentlyReceived: [] } } as never);
  vi.mocked(api.getPurchase).mockResolvedValue(draft);
  vi.mocked(api.savePurchase).mockResolvedValue(draft);
});

describe('PurchasesPage', () => {
  it('lets a user edit and save a draft from purchase details', async () => {
    render(
      <MemoryRouter initialEntries={['/purchases/42']}>
        <Routes><Route path="/purchases/:purchaseId" element={<PurchasesPage />} /></Routes>
      </MemoryRouter>,
    );

    fireEvent.click(await screen.findByRole('button', { name: 'Edit draft' }));
    expect(screen.getByRole('heading', { name: 'Edit draft #42' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Save as draft' }));

    await waitFor(() => expect(api.savePurchase).toHaveBeenCalledWith(expect.objectContaining({
      invoiceNumber: 'INV-42',
    }), 42));
    expect(await screen.findByText('Purchase #42 saved as draft.')).toBeInTheDocument();
  });
});
