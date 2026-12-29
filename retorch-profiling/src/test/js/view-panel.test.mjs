/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {assertExpected, drawn, openPage} from './helpers/page.mjs';
import {report} from './helpers/report.mjs';

test('the panel of a TJob shows its tests, containers, measurements and cost', () => {
  const page = openPage({hash: '#node=login'});
  assertExpected('panel', {panel: page.outline('#graphPanel'), chart: drawn(page, 'graphContChart')});
  assert.equal(page.chart('graphContChart').option.tooltip.valueFormatter(2), '2.000 GB');
  const [login] = report.graph.nodes;
  const [db, web] = login.containers;
  const volumes = openPage({hash: '#node=login', report: {graph: {nodes: [{...login, containers: [{...db, storageGb: 9}, web]}]}}});
  assert.match(volumes.chart('graphContChart').node.getAttribute('aria-label'), /gb=9\.00 GB name=db /, 'the largest total storage, not the largest layer');
});

test('the chart per container shows the chosen resource', () => {
  const page = openPage({hash: '#node=login'});
  const chart = () => {
    const {option, label, height} = drawn(page, 'graphContChart');
    return {label, height, unit: option.xAxis.name, series: option.series.map((s) => [s.name, s.stack || 'grouped', s.color, s.itemStyle.decal.symbol, s.data])};
  };
  page.click('[value="mem"]');
  const mem = chart();
  page.click('[value="cpu"]');
  assertExpected('panel-metrics', {mem, cpu: chart()});
  assert.deepEqual(page.outline('.metric-pick').slice(1), ['[ ]graph.sDisk[ ]graph.sMem[x]graph.sCpu']);
});

test('the panel says what a TJob does not have', () => {
  const page = openPage({hash: '#node=checkout&alt=ibm%2Fbx2'});
  assert.equal(page.chart('graphContChart').node.style.height, '176px');
  const checkout = page.outline('#graphPanel');
  page.click('[data-node="report"]');
  assertExpected('panel-empty', {checkout, report: page.outline('#graphPanel')});
  assert.equal(page.chart('graphContChart'), undefined);
});
