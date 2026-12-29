/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {load} from './helpers/load.mjs';

const {Fmt, I18n} = load(['i18n.js', 'format.js'], ['Fmt', 'I18n']);

test('the figures have the digits, the unit and the language that suit them', () => {
  const show = (format, values) => values.map((value) => Fmt[format](value));
  assert.deepEqual(show('usd', [12.3456, 1, 0.5, 0.01, 0.001]), ['$12.35', '$1.00', '$0.500', '$0.010', '$0.00100']);
  assert.deepEqual(show('dur', [30, 60, 90, 3600, 7200]), ['30 unit.s', '1.0 unit.min', '1.5 unit.min', '1.0 unit.h', '2.0 unit.h']);
  assert.equal(Fmt.pct(12.6), '13 %');
  assert.deepEqual([null, undefined, 0].map((value) => Fmt.orDash(value, Fmt.pct)), ['–', '–', '0 %']);
  I18n.set('de', false);
  assert.equal(Fmt.num(1234.5, 2), '1.234,50');
  assert.equal(Fmt.date(1700000000000), new Date(1700000000000).toLocaleString('de'));
  assert.equal(Fmt.date(0), 'app.unknownDate');
});
