import { describe, expect, it } from 'vitest';
import { isSupportedInvoiceFile } from './invoiceFile';

describe('invoice file upload types', () => {
  it.each(['invoice.pdf', 'invoice.jpeg', 'invoice.jpg', 'invoice.png'])('accepts %s', name => {
    expect(isSupportedInvoiceFile({ name, type: '' })).toBe(true);
  });

  it('rejects unsupported document types', () => {
    expect(isSupportedInvoiceFile({ name: 'invoice.webp', type: 'image/webp' })).toBe(false);
    expect(isSupportedInvoiceFile({ name: 'invoice.txt', type: 'text/plain' })).toBe(false);
  });
});
