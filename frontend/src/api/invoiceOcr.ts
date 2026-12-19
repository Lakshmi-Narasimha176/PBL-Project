import { GlobalWorkerOptions, getDocument } from 'pdfjs-dist';
import pdfWorkerUrl from 'pdfjs-dist/build/pdf.worker.min.mjs?url';
import { createWorker } from 'tesseract.js';

GlobalWorkerOptions.workerSrc = pdfWorkerUrl;

export interface ExtractedInvoiceLine {
  productName: string;
  quantity: number;
  unitCost: number;
  unit?: string;
  batchNumber?: string;
  expiryDate?: string;
  taxRate?: number;
  discountAmount?: number;
}

export interface InvoiceOcrExtraction {
  supplierName?: string;
  invoiceNumber?: string;
  invoiceDate?: string;
  items: ExtractedInvoiceLine[];
  confidencePercent?: number;
  pageCount?: number;
  warnings?: string[];
}

export interface InvoiceOcrProvider {
  extract(file: File, signal: AbortSignal, languages?: string): Promise<InvoiceOcrExtraction>;
}

async function readPdf(file: File, signal: AbortSignal): Promise<HTMLCanvasElement[]> {
  const loadingTask = getDocument({ data: await file.arrayBuffer() });
  try {
    const pdf = await loadingTask.promise;
    if (pdf.numPages > 5) {
      throw new Error(`This PDF has ${pdf.numPages} pages. Browser OCR supports up to 5 pages per invoice.`);
    }
    const pages: HTMLCanvasElement[] = [];
    for (let pageNumber = 1; pageNumber <= pdf.numPages; pageNumber += 1) {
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
  } finally {
    await loadingTask.destroy();
  }
}

async function enhanceForOcr(source: File | HTMLCanvasElement): Promise<HTMLCanvasElement> {
  let image: CanvasImageSource;
  let bitmap: ImageBitmap | undefined;
  if (source instanceof HTMLCanvasElement) {
    image = source;
  } else {
    bitmap = await createImageBitmap(source, { imageOrientation: 'from-image' });
    image = bitmap;
  }
  const width = 'width' in image ? Number(image.width) : 0;
  const height = 'height' in image ? Number(image.height) : 0;
  const scale = Math.min(2, 2400 / Math.max(width, height));
  const canvas = document.createElement('canvas');
  canvas.width = Math.max(1, Math.round(width * scale));
  canvas.height = Math.max(1, Math.round(height * scale));
  const context = canvas.getContext('2d', { willReadFrequently: true });
  if (!context) { bitmap?.close(); throw new Error('Image enhancement is unavailable.'); }
  context.drawImage(image, 0, 0, canvas.width, canvas.height);
  const pixels = context.getImageData(0, 0, canvas.width, canvas.height);
  for (let index = 0; index < pixels.data.length; index += 4) {
    const gray = (pixels.data[index] * 0.299 + pixels.data[index + 1] * 0.587
      + pixels.data[index + 2] * 0.114 - 128) * 1.45 + 128;
    const value = Math.max(0, Math.min(255, gray));
    pixels.data[index] = value;
    pixels.data[index + 1] = value;
    pixels.data[index + 2] = value;
  }
  context.putImageData(pixels, 0, 0);
  bitmap?.close();
  return canvas;
}

export function parseInvoiceText(rawText: string): InvoiceOcrExtraction {
  const normalizeDigits = (value: string) => value.replace(/[\u0966-\u096f]/g,
    digit => String(digit.charCodeAt(0) - 0x0966));
  const text = normalizeDigits(rawText);
  const lines = text.split(/\r?\n/).map((line) => line.trim()).filter(Boolean);
  const sourceLines = rawText.split(/\r?\n/).map((line) => line.trim()).filter(Boolean);
  const invoiceNumber = text.match(/(?:invoice|bill)\s*(?:no\.?|number|#)\s*[:#-]?\s*([A-Z0-9/-]{3,})/i)?.[1];
  const rawDate = text.match(/(?:invoice\s*)?date\s*[:#-]?\s*(\d{1,4}[./-]\d{1,2}[./-]\d{1,4})/i)?.[1];
  const invoiceDate = rawDate ? normalizeDate(rawDate) : undefined;
  const supplierName = lines.find((line) => line.length >= 3 && line.length <= 80
    && !/^(invoice|tax invoice|bill to|ship to|date|gstin|phone|www\.)/i.test(line));
  const items: ExtractedInvoiceLine[] = [];
  for (let index = 0; index < lines.length; index += 1) {
    const line = lines[index];
    const sourceLine = sourceLines[index] ?? line;
    const batchNumber = sourceLine.match(/\b(?:batch|lot)(?:\s*(?:no\.?|number|#))?\s*[:#=-]\s*([^\s]+)/iu)?.[1];
    const rawExpiry = sourceLine.match(/\b(?:expiry|exp|expires)(?:\s*date)?\s*[:#=-]\s*(\d{1,4}[./-]\d{1,2}[./-]\d{1,4})/i)?.[1];
    const expiryDate = rawExpiry ? normalizeDate(normalizeDigits(rawExpiry)) : undefined;
    const cleanLine = line
      .replace(/\b(?:batch|lot)(?:\s*(?:no\.?|number|#))?\s*[:#=-]\s*[^\s]+/iu, ' ')
      .replace(/\b(?:expiry|exp|expires)(?:\s*date)?\s*[:#=-]\s*\d{1,4}[./-]\d{1,2}[./-]\d{1,4}/i, ' ')
      .trim();
    // Accept a conservative table-like shape: description, quantity, unit price, line total.
    const match = cleanLine.match(/^(.{2,}?)\s+(\d+(?:\.\d{1,4})?)\s+(?:₹|rs\.?\s*)?(\d+(?:,\d{3})*(?:\.\d{1,4})?)\s+(?:₹|rs\.?\s*)?(\d+(?:,\d{3})*(?:\.\d{1,4})?)\s*$/i);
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

export const invoiceOcrProvider: InvoiceOcrProvider = {
  async extract(file, signal, languages = 'eng') {
    const supportedLanguages = new Set(['eng', 'eng+hin', 'eng+tam', 'eng+tel', 'eng+kan', 'eng+mar']);
    if (!supportedLanguages.has(languages)) throw new Error('Choose a supported OCR language combination.');
    const sources: (File | HTMLCanvasElement)[] = file.type === 'application/pdf'
      ? await readPdf(file, signal)
      : [file];
    const worker = await createWorker(languages);
    try {
      let text = '';
      let confidenceSum = 0;
      let confidencePages = 0;
      for (const source of sources) {
        if (signal.aborted) throw new DOMException('OCR cancelled', 'AbortError');
        const result = await worker.recognize(source);
        let pageText = result.data.text;
        let pageConfidence = result.data.confidence;
        if (result.data.confidence < 60 || pageText.trim().length < 24) {
          const enhanced = await enhanceForOcr(source);
          if (signal.aborted) throw new DOMException('OCR cancelled', 'AbortError');
          const retry = await worker.recognize(enhanced);
          if (retry.data.confidence > pageConfidence) {
            pageText = retry.data.text;
            pageConfidence = retry.data.confidence;
          }
        }
        confidenceSum += pageConfidence;
        confidencePages += 1;
        text += `\n${pageText}`;
      }
      const parsed = parseInvoiceText(text);
      const confidencePercent = confidencePages ? Math.round(confidenceSum / confidencePages) : 0;
      const warnings = [...(parsed.items.length ? [] : ['No table-like item lines were recognized.']),
        ...(confidencePercent < 60 ? ['OCR confidence is low; verify every field against the original.'] : [])];
      return { ...parsed, confidencePercent, pageCount: sources.length, warnings };
    } finally {
      await worker.terminate();
    }
  },
};
