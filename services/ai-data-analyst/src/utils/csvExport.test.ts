import assert from 'node:assert/strict';
import { describe, it } from 'node:test';

import {
  escapeCsvCell,
  filterTableRows,
  sanitizeCsvFileName,
  tableToCsv,
  tablesToCombinedCsv,
} from './csvExport.ts';
import type { ReportTable } from '../types.ts';

describe('csvExport utilities', () => {
  it('escapes commas, quotes, newlines, and nullish values per RFC 4180', () => {
    assert.equal(escapeCsvCell(null), '');
    assert.equal(escapeCsvCell(undefined), '');
    assert.equal(escapeCsvCell(4200.5), '4200.5');
    assert.equal(escapeCsvCell('Dar es Salaam'), 'Dar es Salaam');
    assert.equal(escapeCsvCell('Coffee, Tea'), '"Coffee, Tea"');
    assert.equal(escapeCsvCell('He said "OK"'), '"He said ""OK"""');
    assert.equal(escapeCsvCell('Line 1\nLine 2'), '"Line 1\nLine 2"');
  });

  it('sanitizes filenames safely into .csv extension', () => {
    assert.equal(sanitizeCsvFileName('Top Products / 2026!'), 'Top_Products_2026.csv');
    assert.equal(sanitizeCsvFileName('   ', 'export'), 'export.csv');
    assert.equal(sanitizeCsvFileName('sales.csv'), 'sales.csv');
  });

  it('serializes a single analyzed table with optional search filtering', () => {
    const table: ReportTable = {
      title: 'Revenue by Category',
      columns: ['Category', 'Revenue (TZS)', 'Notes'],
      rows: [
        ['Coffee, Arabica', 150000, 'Top "seller"'],
        ['Tea', 90000, null],
      ],
    };

    const fullCsv = tableToCsv(table, '', false);
    assert.equal(
      fullCsv,
      [
        'Category,Revenue (TZS),Notes',
        '"Coffee, Arabica",150000,"Top ""seller"""',
        'Tea,90000,',
      ].join('\r\n'),
    );

    const filteredCsv = tableToCsv(table, 'tea', false);
    assert.equal(
      filteredCsv,
      ['Category,Revenue (TZS),Notes', 'Tea,90000,'].join('\r\n'),
    );
  });

  it('combines multiple tables cleanly with section headers and skips non-matching tables on filter', () => {
    const tables: ReportTable[] = [
      {
        title: 'Summary KPIs',
        columns: ['Metric', 'Value'],
        rows: [['Gross Sales', 500000]],
      },
      {
        title: 'Branches',
        columns: ['Branch', 'City'],
        rows: [
          ['HQ', 'Dar es Salaam'],
          ['North', 'Arusha'],
        ],
      },
    ];

    const combined = tablesToCombinedCsv(tables, '', false);
    assert.equal(
      combined,
      [
        'Summary KPIs',
        'Metric,Value',
        'Gross Sales,500000',
        '',
        'Branches',
        'Branch,City',
        'HQ,Dar es Salaam',
        'North,Arusha',
      ].join('\r\n'),
    );

    const filteredCombined = tablesToCombinedCsv(tables, 'arusha', false);
    assert.equal(
      filteredCombined,
      ['Branches', 'Branch,City', 'North,Arusha'].join('\r\n'),
    );

    assert.equal(filterTableRows(tables[1].rows, 'arusha').length, 1);
  });
});
