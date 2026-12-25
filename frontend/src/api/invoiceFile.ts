const SUPPORTED_INVOICE_EXTENSIONS = /\.(?:pdf|jpe?g|png)$/i;

export function isSupportedInvoiceFile(file: { name: string; type: string }): boolean {
  return file.type === 'application/pdf'
    || file.type === 'image/jpeg'
    || file.type === 'image/png'
    || SUPPORTED_INVOICE_EXTENSIONS.test(file.name);
}
