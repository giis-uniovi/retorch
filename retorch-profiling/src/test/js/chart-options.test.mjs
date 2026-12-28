/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {load} from './helpers/load.mjs';

const {ChartOptions} = load(['i18n.js', 'format.js', 'html.js', 'theme.js', 'charts/style.js',
  'charts/patterns.js', 'charts/options.js'], ['ChartOptions'], {vars: {'--card': '#eee'}});
const fonts = {root: 16, w: 800, text: 14, narrow: false};

test('pie options preserve values and patterns and escape tooltip labels', () => {
  const options = ChartOptions.pie(fonts, [{name: '<x>', color: '#123', value: 3, pattern: 'dots'}]);
  assert.equal(options.series[0].itemStyle.borderColor, '#eee');
  assert.equal(options.series[0].data[0].value, 3);
  assert.equal(options.series[0].data[0].itemStyle.decal.symbol, 'circle');
  assert.match(options.tooltip.formatter({name: '<x>', value: 3, percent: 100}), /&lt;x&gt;/);
});

test('bar options support both orientations and grouped or stacked series', () => {
  const spec = {categories: ['a'], stacks: [{name: 'p', values: [5]}], format: String};
  const horizontal = ChartOptions.stacked(fonts, {...spec, horizontal: true});
  assert.equal(horizontal.yAxis.type, 'category');
  assert.equal(horizontal.yAxis.inverse, true);
  assert.equal(horizontal.series[0].stack, 'cost');
  assert.equal(horizontal.tooltip.valueFormatter, String);
  const vertical = ChartOptions.stacked(fonts, {...spec, grouped: true});
  assert.equal(vertical.xAxis.type, 'category');
  assert.equal(vertical.series[0].stack, undefined);
});
