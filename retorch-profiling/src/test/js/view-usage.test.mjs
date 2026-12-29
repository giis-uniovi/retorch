/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {assertExpected, drawn, openPage} from './helpers/page.mjs';

test('the usage chart and its data table show the measurements', () => {
  const page = openPage();
  assertExpected('usage', {card: page.outline('#usageCard'), chart: drawn(page, 'usage')});
  const {tooltip, xAxis} = page.chart('usage').option;
  assert.equal(tooltip.valueFormatter(1.234), '1.23');
  assert.equal(xAxis.axisLabel.formatter(90), '1.5 unit.min');
});

test('zooming the usage chart or the execution graph zooms the other one, and a new render keeps the zoom', () => {
  const page = openPage();
  const zooms = (id) => drawn(page, id).option.dataZoom.map((z) => [z.start, z.end]);
  page.chart('usage').fire('datazoom', {batch: [{start: 20, end: 60}]});
  assert.deepEqual(page.chart('graphChart').actions, [{type: 'dataZoom', start: 20, end: 60}]);
  assert.deepEqual(page.chart('usage').actions, []);
  page.chart('graphChart').fire('datazoom', {startValue: 5});
  assert.deepEqual(page.chart('usage').actions, []);
  page.chart('graphChart').fire('datazoom', {start: 10, end: 30});
  assert.deepEqual(page.chart('usage').actions, [{type: 'dataZoom', start: 10, end: 30}]);
  page.click('[value="dark"]');
  assert.deepEqual([zooms('usage'), zooms('graphChart')], [[[10, 30], [10, 30]], [[10, 30], [10, 30]]]);
});
