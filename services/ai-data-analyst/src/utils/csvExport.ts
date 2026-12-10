import type { ReportTable } from '../types';

export function escapeCsvCell(value: string | number | null | undefined): string {
  if (value === null || value === undefined) return '';
  const str = String(value);
  if (/[",\r\n]/.test(str)) {
    return `"${str.replace(/"/g, '""')}"`;
  }
  return str;
}

export function sanitizeCsvFileName(name: string, fallback = 'analyzed_data'): string {
  const withoutExt = name.trim().replace(/\.csv$/i, '');
  const cleaned = withoutExt
    .replace(/[^a-zA-Z0-9_-]+/g, '_')
    .replace(/^_+|_+$/g, '');
  const base = cleaned || fallback;
  return `${base}.csv`;
}

export function filterTableRows(
  rows: Array<Array<string | number | null>>,
  searchQuery = '',
): Array<Array<string | number | null>> {
  const trimmed = searchQuery.trim().toLowerCase();
  if (!trimmed) return rows;
  return rows.filter((row) =>
    row.some((cell) => cell !== null && cell !== undefined && String(cell).toLowerCase().includes(trimmed)),
  );
}

export function tableToCsv(
  table: ReportTable,
  searchQuery = '',
  includeBom = true,
): string {
  const columns = Array.isArray(table.columns) ? table.columns : [];
  const rows = filterTableRows(Array.isArray(table.rows) ? table.rows : [], searchQuery);
  const lines: string[] = [];

  if (columns.length > 0) {
    lines.push(columns.map((col) => escapeCsvCell(col)).join(','));
  }
  for (const row of rows) {
    lines.push(row.map((cell) => escapeCsvCell(cell)).join(','));
  }

  const body = lines.join('\r\n');
  return includeBom ? `\uFEFF${body}` : body;
}

export function tablesToCombinedCsv(
  tables: ReportTable[],
  searchQuery = '',
  includeBom = true,
): string {
  if (!tables || tables.length === 0) {
    return includeBom ? '\uFEFF' : '';
  }

  if (tables.length === 1) {
    return tableToCsv(tables[0], searchQuery, includeBom);
  }

  const sections: string[] = [];
  const hasFilter = Boolean(searchQuery.trim());

  for (const table of tables) {
    const filteredRows = filterTableRows(Array.isArray(table.rows) ? table.rows : [], searchQuery);
    if (hasFilter && filteredRows.length === 0) {
      continue;
    }

    const lines: string[] = [];
    if (table.title) {
      lines.push(escapeCsvCell(table.title));
    }
    if (Array.isArray(table.columns) && table.columns.length > 0) {
      lines.push(table.columns.map((col) => escapeCsvCell(col)).join(','));
    }
    for (const row of filteredRows) {
      lines.push(row.map((cell) => escapeCsvCell(cell)).join(','));
    }
    sections.push(lines.join('\r\n'));
  }

  const body = sections.join('\r\n\r\n');
  return includeBom ? `\uFEFF${body}` : body;
}

export function triggerCsvDownload(filename: string, csvContent: string): void {
  const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = sanitizeCsvFileName(filename);
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  URL.revokeObjectURL(url);
}
