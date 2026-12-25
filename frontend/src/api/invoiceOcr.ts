import { GlobalWorkerOptions, getDocument } from 'pdfjs-dist';
import pdfWorkerUrl from 'pdfjs-dist/build/pdf.worker.min.mjs?url';
import { createWorker } from 'tesseract.js';

GlobalWorkerOptions.workerSrc = pdfWorkerUrl;

export interface ExtractedInvoiceLine {
  productName: string;
  quantity: number;
  unitCost: number;
  taxRate?: number;
  discountAmount?: number;
  unit?: string;
  batchNumber?: string;
  expiryDate?: string;
}

export interface InvoiceOcrExtraction {
  supplierName?: string;
  invoiceNumber?: string;
  invoiceDate?: string;
  items: ExtractedInvoiceLine[];
}

export type InvoiceMatchStatus = 'MATCHED' | 'QUARANTINED';

export function classifyInvoiceProduct(productName: string, catalogue: { id: number; name: string; sku?: string | null; active: boolean }[]) {
  const normalize = (value: string) => value.normalize('NFKC').toLowerCase().replace(/[^\p{L}\p{N}\p{M}]/gu, '');
  const normalizedName = normalize(productName);
  const matches = catalogue.filter(product => product.active && normalizedName
    && (normalize(product.name) === normalizedName || (product.sku && normalize(product.sku) === normalizedName)));
  return {
    productId: matches.length === 1 ? matches[0].id : null,
    status: matches.length === 1 ? 'MATCHED' as const : 'QUARANTINED' as const,
    confidence: matches.length === 1 ? 'high' as const : 'low' as const,
    reason: matches.length === 0 ? 'No exact catalogue match.' : 'Multiple exact catalogue matches.'
  };
}

export interface InvoiceOcrProvider {
  extract(file: File, signal: AbortSignal, languages?: string): Promise<InvoiceOcrExtraction>;
}

async function readPdf(file: File, signal: AbortSignal): Promise<HTMLCanvasElement[]> {
  const pdf = await getDocument({ data: await file.arrayBuffer() }).promise;
  const pages: HTMLCanvasElement[] = [];
  for (let pageNumber = 1; pageNumber <= Math.min(pdf.numPages, 5); pageNumber += 1) {
    if (signal.aborted) throw new DOMException('OCR cancelled', 'AbortError');
    const page = await pdf.getPage(pageNumber);
    const viewport = page.getViewport({ scale: 1.8 });
    const canvas = document.createElement('canvas');
    canvas.width = Math.ceil(viewport.width);
    canvas.height = Math.ceil(viewport.height);
    await page.render({ canvas, canvasContext: canvas.getContext('2d')!, viewport }).promise;
    pages.push(canvas);
  }
  return pages;
}

export function parseInvoice(rawText: string): InvoiceOcrExtraction {
  const text = rawText.replace(/[०-९]/g, digit => String(digit.charCodeAt(0) - 0x966));
  const lines = text.split(/\r?\n/).map((line) => line.trim()).filter(Boolean);
  const invoiceNumber = text.match(/(?:invoice|bill)\s*(?:no\.?|number|#)\s*[:#-]?\s*([A-Z0-9/-]{3,})/i)?.[1];
  const rawDate = text.match(/(?:invoice\s*)?date\s*[:#-]?\s*(\d{1,4}[./-]\d{1,2}[./-]\d{1,4})/i)?.[1];
  const invoiceDate = rawDate ? normalizeDate(rawDate) : undefined;
  const supplierName = lines.find((line) => line.length >= 3 && line.length <= 80
    && !/^(invoice|tax invoice|bill to|ship to|date|gstin|phone|www\.)/i.test(line));
  const items: ExtractedInvoiceLine[] = [];
  for (const rawLine of lines) {
    const batchNumber = rawLine.match(/\b(?:batch|lot)(?:\s*(?:no\.?|number|#))?\s*[:#=-]\s*([\p{L}\p{N}/_-]+)/iu)?.[1];
    const expiryText = rawLine.match(/\b(?:expiry|exp|expires)(?:\s*date)?\s*[:#=-]\s*(\d{1,4}[./-]\d{1,2}[./-]\d{1,4})/i)?.[1];
    const expiryDate = expiryText ? normalizeDate(expiryText) : undefined;
    const line = rawLine.replace(/\s+\b(?:batch|lot|expiry|exp|expires)(?:\s*(?:no\.?|number|date|#))?\s*[:#=-].*$/iu, '').trim();
    // Prefer explicitly labeled columns when present. Unlabeled totals remain review suggestions.
    const labeled = line.match(/^(.+?)\s+([\d.]+)\s*(kg|g|litres?|liters?|l|pcs?|packs?|quintals?)\s+(?:₹|rs\.?\s*)?([\d,]+(?:\.\d+)?)\s*(?:discount|disc\.?)\s*[:=-]?\s*([\d,]+(?:\.\d+)?)\s*(?:gst|tax)\s*[:=-]?\s*([\d.]+)\s*%?/i);
    if (labeled) {
      const quantity = Number(labeled[2]); const unitCost = Number(labeled[4].replaceAll(',', ''));
      const discountAmount = Number(labeled[5].replaceAll(',', '')); const taxRate = Number(labeled[6]);
      if (quantity > 0 && [quantity, unitCost, discountAmount, taxRate].every(Number.isFinite)) {
        items.push({ productName: labeled[1].trim(), quantity, unitCost, unit: labeled[3], discountAmount, taxRate, batchNumber, expiryDate });
      }
      continue;
    }
    // Accept a conservative table-like shape: description, quantity, unit price, line total.
    const match = line.match(/^(.{2,}?)\s+(\d+(?:\.\d{1,4})?)\s+(?:₹|rs\.?\s*)?(\d+(?:,\d{3})*(?:\.\d{1,4})?)\s+(?:₹|rs\.?\s*)?(\d+(?:,\d{3})*(?:\.\d{1,4})?)\s*$/i);
    if (!match || /^(subtotal|total|tax|discount|grand total)/i.test(match[1].trim())) continue;
    const quantity = Number(match[2]);
    const unitCost = Number(match[3].replaceAll(',', ''));
    if (quantity > 0 && Number.isFinite(unitCost)) {
      items.push({ productName: match[1].trim(), quantity, unitCost, batchNumber, expiryDate });
    }
  }
  return { supplierName, invoiceNumber, invoiceDate, items };
}

function normalizeDate(value: string): string | undefined {
  const parts = value.split(/[./-]/);
  if (parts.length !== 3) return undefined;
  let year: number; let month: number; let day: number;
  if (parts[0].length === 4) [year, month, day] = parts.map(Number);
  else {
    day = Number(parts[0]); month = Number(parts[1]); year = Number(parts[2]);
    if (year < 100) year += year < 70 ? 2000 : 1900;
  }
  const result = new Date(Date.UTC(year, month - 1, day));
  if (result.getUTCFullYear() !== year || result.getUTCMonth() !== month - 1 || result.getUTCDate() !== day) return undefined;
  return `${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}`;
}

async function prepareImage(source: File | HTMLCanvasElement): Promise<HTMLCanvasElement> {
  const bitmap = source instanceof File ? await createImageBitmap(source) : null;
  try {
    const image = bitmap ?? (source as HTMLCanvasElement);
    const canvas = document.createElement('canvas');
    canvas.width = image.width;
    canvas.height = image.height;
    const context = canvas.getContext('2d');
    if (!context) throw new Error('Image processing is unavailable.');
    context.fillStyle = 'white';
    context.fillRect(0, 0, canvas.width, canvas.height);
    context.filter = 'grayscale(1) contrast(1.35)';
    context.drawImage(image as CanvasImageSource, 0, 0);
    return canvas;
  } finally {
    bitmap?.close();
  }
}

export const invoiceOcrProvider: InvoiceOcrProvider = {
  async extract(file, signal, languages = 'eng') {
    const sources: (File | HTMLCanvasElement)[] = file.type === 'application/pdf'
      ? await readPdf(file, signal)
      : [file];
    const worker = await createWorker(languages);
    try {
      let text = '';
      for (const source of sources) {
        if (signal.aborted) throw new DOMException('OCR cancelled', 'AbortError');
        const result = await worker.recognize(await prepareImage(source));
        text += `\n${result.data.text}`;
      }
      return parseInvoice(text);
    } finally {
      await worker.terminate();
    }
  },
};
