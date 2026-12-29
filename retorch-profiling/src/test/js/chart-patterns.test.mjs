/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {createDocument} from './helpers/dom.mjs';
import {load} from './helpers/load.mjs';
import {assertExpected} from './helpers/page.mjs';

test('every pattern is drawn over the colour, for any density of the screen, and drawn once', () => {
  const window = {devicePixelRatio: 2};
  const {ChartPatterns} = load(['charts/patterns.js'], ['ChartPatterns'], {globals: {window, document: createDocument('', 0)}});
  const kinds = [0, 1, 2, 3, 4, 5, 6].map(ChartPatterns.cyclePattern);
  assertExpected('patterns', Object.fromEntries(kinds.map((kind) => [kind, {decal: ChartPatterns.decal(kind), fill: ChartPatterns.pattern(kind, 'red')}])));
  assert.equal(kinds[6], kinds[0]);
  assert.equal(ChartPatterns.pattern('dots', 'red'), ChartPatterns.pattern('dots', 'red'));
  assert.notEqual(ChartPatterns.pattern('dots', 'red'), ChartPatterns.pattern('dots', 'blue'));
  assert.equal(ChartPatterns.pattern(undefined, 'red'), 'red');
  assert.equal(ChartPatterns.decal('unknown').symbol, 'none');
  window.devicePixelRatio = undefined;
  assert.equal(ChartPatterns.pattern('stripes', 'green').scaleX, 1);
});
