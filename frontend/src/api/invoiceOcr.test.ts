import { describe, expect, it } from 'vitest';
import { parseInvoiceText } from './invoiceOcr';

describe('invoice OCR review suggestions', () => {
  it('extracts owner-reviewable lot and expiry suggestions from item lines', () => {
    const result = parseInvoiceText(`
      ABC Wholesale
      Invoice No: INV-123
      Invoice Date: 10/12/2026
      Rice 2 10.50 21.00 Batch No: LOT-A1 Expiry Date: 31/12/2027
    `);

    expect(result.items).toHaveLength(1);
    expect(result.items[0]).toMatchObject({
      productName: 'Rice', quantity: 2, unitCost: 10.5, batchNumber: 'LOT-A1', expiryDate: '2027-12-31',
    });
  });

  it('normalizes Devanagari numeric characters and ignores invalid expiry dates', () => {
    const result = parseInvoiceText('Rice २ 10.50 21.00 Lot: चावल-२ Exp: 31/02/2027');
    expect(result.items[0]).toMatchObject({ productName: 'Rice', quantity: 2, batchNumber: 'चावल-२' });
    expect(result.items[0].expiryDate).toBeUndefined();
  });
});
