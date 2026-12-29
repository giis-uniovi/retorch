/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {assertExpected, drawn, openPage} from './helpers/page.mjs';

test('the breakdown of the selected alternative by phase and by cloud object', () => {
  const page = openPage();
  const byPhase = {card: page.outline('#detail'), bars: drawn(page, 'byTjob'), phases: drawn(page, 'byPhase'), objects: drawn(page, 'byObject')};
  assert.equal(page.chart('byPhase').option.tooltip.formatter({name: '<setup>', value: 2, percent: 12.34}), '&lt;setup&gt;: $2.00 (12.3%)');
  page.click('#tabs [data-v="object"]');
  const {label, option} = drawn(page, 'byTjob');
  assertExpected('detail', {byPhase, byObject: {label, data: page.outline('#byTjobData'), categories: option.xAxis.data, series: option.series}});
});

test('an alternative without cost has no percentages and no break-even', () => {
  const free = {id: 'free', provider: 'AWS', kind: 'CONTAINER', label: 'free', region: 'r', hourlyPrice: 0, total: 0,
    items: [{object: 'compute', tjob: 'login', phase: 'tjob-setup', cost: 0}], reservations: []};
  const page = openPage({report: {alternatives: [free, {...free, id: 'vm', kind: 'VM'}], durationSec: 0}});
  assert.deepEqual(page.outline('#detailKpis'), ['detail.total: $0.00000', 'detail.used: $0.00000', 'detail.over: $0.00000', 'detail.price: detail.perUse']);
  assert.deepEqual(page.outline('#byObjectData').slice(-1), ['obj.compute | $0.00000 | 0.0']);
  assert.match(drawn(page, 'byObject').label, /obj.compute 0 %/);
  assert.equal(page.outline('#simBe').at(-1), 'AWS · free | $0.00000 | $0.00000 | – | – | sim.be.not');
});
