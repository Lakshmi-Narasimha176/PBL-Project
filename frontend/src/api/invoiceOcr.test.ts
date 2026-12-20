import { describe, expect, it } from 'vitest';
import { parseInvoice } from './invoiceOcr';

describe('invoice suggestions', () => {
  it('reads labeled quantities, tax, discounts and lot details', () => {
    const result = parseInvoice('Rice २ kg १०.५० Discount १.०० GST ५% Lot: R-12 Expiry: 31/12/2028');
    expect(result.items).toEqual([{ productName: 'Rice', quantity: 2, unitCost: 10.5, unit: 'kg',
      discountAmount: 1, taxRate: 5, batchNumber: 'R-12', expiryDate: '2028-12-31' }]);
  });
  it('leaves invalid expiry dates empty', () => {
    expect(parseInvoice('Rice 2 10.50 21.00 Expiry: 31/02/2028').items[0].expiryDate).toBeUndefined();
  });
});
