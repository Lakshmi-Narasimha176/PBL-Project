export interface ExtractedInvoiceLine {
  productName: string;
  quantity: number;
  unitCost: number;
  taxRate?: number;
  discountAmount?: number;
}

export interface InvoiceOcrExtraction {
  supplierName?: string;
  invoiceNumber?: string;
  invoiceDate?: string;
  items: ExtractedInvoiceLine[];
}

export interface InvoiceOcrProvider {
  extract(file: File, signal: AbortSignal): Promise<InvoiceOcrExtraction>;
}

export const invoiceOcrProvider: InvoiceOcrProvider | null = null;
