/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {assertExpected, drawn, openPage} from './helpers/page.mjs';

test('the alternatives card, the table and the comparison show the same alternatives', () => {
  const page = openPage();
  assertExpected('alternatives', {card: page.outline('#altCard'), chart: drawn(page, 'compare'), table: page.outline('#tableCard'),
    comparison: page.outline('#cmpCard'), comparisonChart: drawn(page, 'cmpChart')});
  const {tooltip, yAxis} = page.chart('compare').option;
  assert.equal(tooltip.valueFormatter(2), '$2.00');
  assert.equal(yAxis.axisLabel.formatter('D2', 0), '{i_0|} {k_0|} D2');
  // a long name is wrapped at spaces, a longer word is split, and nothing is cut
  assert.equal(yAxis.axisLabel.formatter(`AWS Device Farm · Chrome + Azure Serverless containers ${'x'.repeat(45)}`, 0),
    `{i_0|} {k_0|} AWS Device Farm · Chrome + Azure\nServerless containers\n${'x'.repeat(41)}\nxxxx`);
  assert.match(page.chart('compare').node.getAttribute('aria-label'), / min=\$0\.750 /);
});

test('the filters, the metric, the order and the grouping change what is shown', () => {
  const page = openPage({hash: '#noprov=Azure&kind=VM&metric=pct&sort=provider&over=0&cmpgroup=tjob&cmpids=az%2FD2,ibm%2Fbx2'});
  assertExpected('alternatives-options', {card: page.outline('#altCard'), chart: drawn(page, 'compare'), table: page.outline('#table'), comparison: page.outline('#cmpCard')});
  assert.equal(page.chart('compare').option.tooltip.valueFormatter(50), '50 %');
  assert.equal(page.chart('cmpChart').node.style.height, '224px');
});
