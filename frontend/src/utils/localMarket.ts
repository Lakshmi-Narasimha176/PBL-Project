export function defaultMarketForCity(city: string | null | undefined): string {
  const normalized = (city ?? '').toLowerCase().replace(/[^a-z]/g, '');
  if (normalized.includes('bengaluru') || normalized.includes('bangalore')) return 'KR Market';
  if (normalized.includes('chennai')) return 'Koyambedu Market';
  return city ?? '';
}
