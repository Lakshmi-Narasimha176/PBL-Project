/** Format calendar dates in the user's local timezone without UTC date drift. */
export function localDateString(date = new Date()): string {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

export function dateDaysAgo(daysAgo: number, now = new Date()): string {
  const date = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  date.setDate(date.getDate() - daysAgo);
  return localDateString(date);
}

/** Convert a date-input value to the start of that local calendar day. */
export function localDateStartIso(date: string): string {
  return new Date(`${date}T00:00:00`).toISOString();
}

export function localDateEndExclusiveIso(date: string): string {
  const end = new Date(`${date}T00:00:00`);
  end.setDate(end.getDate() + 1);
  return end.toISOString();
}
