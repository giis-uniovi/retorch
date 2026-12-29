/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {plain} from './helpers/load.mjs';
import {assertExpected, drawn, openPage} from './helpers/page.mjs';

/* The rectangles that the custom series draws for a TJob: 1 s is 1 px, a row is 100 px high. */
function bar(page, row) {
  const {data, renderItem} = page.chart('graphChart').option.series.at(-1);
  const api = {value: (dimension) => data[row][dimension], coord: ([x, y]) => [x, y * 100], size: ([width, height]) => [width, height * 100]};
  return plain(renderItem({}, api));
}

test('the execution graph has a row per TJob with its phases, a placeholder without measurements and the selection', () => {
  const page = openPage({hash: '#node=login'});
  assert.ok(!page.find('#graphCard').hidden);
  const {tooltip} = page.chart('graphChart').option;
  const tip = (id) => tooltip.formatter({seriesType: 'custom', data: page.chart('graphChart').option.series.at(-1).data.find((d) => d[5] === id)});
  assertExpected('graph', {list: page.outline('#tjobList'), chart: drawn(page, 'graphChart'), bars: [bar(page, 0), bar(page, 1), bar(page, 3)],
    tooltips: [tip('login'), tip('report')]});
  assert.equal(tooltip.formatter({seriesType: 'bar'}), '');
});

test('clicking a bar selects its TJob and clicking the background closes it', () => {
  const page = openPage();
  assert.ok(!page.find('#graphHint').hidden);
  page.chart('graphChart').fire('click', {seriesType: 'bar', data: [0, 0, 0, 0, 0, 'login']});
  assert.ok(page.find('#graphPanel').hidden);
  page.chart('graphChart').fire('click', {seriesType: 'custom', data: [1, 0, 0, 0, 0, 'checkout']});
  assert.equal(page.text('#graphPanelTitle'), 'checkout');
  assert.equal(page.document.activeElement, page.document.body, 'the mouse does not need the focus in the panel');
  assert.equal(page.announced(), 'graph.selected id=checkout n=0');
  assert.ok(page.find('#graphHint').hidden);
  page.chart('graphChart').fireBackground('click', {target: {}});
  assert.ok(!page.find('#graphPanel').hidden);
  page.chart('graphChart').fireBackground('click', {});
  assert.ok(page.find('#graphPanel').hidden);
  assert.equal(page.document.activeElement, page.document.body);
  assert.deepEqual(page.outline('#tjobList').filter((line) => line.includes('*')), []);
});
