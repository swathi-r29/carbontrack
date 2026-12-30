/**
 * csv.js
 * RFC 4180 CSV cell escaping with formula-injection neutralization
 * (prefixes leading =, +, -, @, tab, CR with a single quote so spreadsheet apps
 * cannot execute exported strings as formulas).
 */
export function escapeCsvCell(value) {
  const raw = String(value ?? '');
  const neutralized = /^[=+\-@\t\r]/.test(raw) ? `'${raw}` : raw;
  return `"${neutralized.replaceAll('"', '""')}"`;
}

export function buildCsvRow(cells) {
  return cells.map(escapeCsvCell).join(',');
}
