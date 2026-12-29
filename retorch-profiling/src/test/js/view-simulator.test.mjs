/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {assertExpected, drawn, openPage} from './helpers/page.mjs';
import {report} from './helpers/report.mjs';

test('the projection compares the monthly cost of the alternatives', () => {
  const page = openPage({hash: '#pattern=always&buy=1-NO_UPFRONT&runs=23'});
  assertExpected('simulator', {card: page.outline('#simCard'), chart: drawn(page, 'simChart')});
  const {yAxis, tooltip} = page.chart('simChart').option;
  assert.deepEqual([0, 5, 10, 1000].map(yAxis.axisLabel.formatter), ['$0', '$5.00', '$10', '$1,000']);
  assert.equal(tooltip.valueFormatter(5), '$5.00');
  assert.deepEqual(openPage({hash: '#pattern=always', report: {alternatives: [report.alternatives[0]]}}).outline('#simNotes'), [], 'there is no container service to explain');
});

test('some hours per day: utilisation, alternatives that do not fit and lines of the chart', () => {
  const page = openPage({hash: '#pattern=hours&hours=2.5&runs=3&days=31&disc=50'});
  const lines = drawn(page, 'simChart').option.series.map((s) => [s.name, s.lineStyle.type, s.data]);
  assertExpected('simulator-hours', {card: page.outline('#simCard'), lines});
  assert.match(page.text('#simNotes .warn'), /^sim.nofitWarn/);
  assert.equal(page.text('#simNotes .note'), 'sim.containerNote');
});

test('an input out of range is marked with its error while the projection uses the closest valid value', () => {
  const page = openPage();
  assert.deepEqual(page.outline('#simNotes'), []);
  page.choose('#simBuy', '1-NO_UPFRONT');
  page.tick(120);
  assert.equal(page.text('#simNotes .note'), 'sim.resNotApplied');
  assert.equal(page.outline('#simTable').at(-1), 'IBM · bx2 [madrid] | sim.mode.perRun | $220.00 | $2,640.00 | –');
  const field = (id) => [page.find(id).getAttribute('aria-invalid'), page.find(id).getAttribute('aria-describedby'), page.outline(id + 'Err')];
  page.type('#simRuns', '2000');
  page.type('#simHours', 'abc');
  page.tick(120);
  assert.deepEqual(field('#simRuns'), ['true', 'simRunsErr', ['sim.err max=1,000 min=0.1']]);
  assert.deepEqual(field('#simHours'), ['true', 'simHoursErr', ['sim.err max=24 min=0.5']]);
  assert.equal(page.find('#simRuns').value, '2000');
  assert.match(page.window.url, /^#runs=1000&buy=1-NO_UPFRONT$/);
  page.type('#simRuns', '5');
  page.tick(120);
  assert.deepEqual(field('#simRuns'), ['false', null, []]);
});

test('in a narrow screen, where a row is a card, each cell says its column, and the figures are aligned with their header', () => {
  const page = openPage();
  for (const [table, unlabelled] of [['#table', 2], ['#simTable', 1], ['#simBe', 1]]) {
    const cells = (row) => row.children.filter((cell) => cell.tag).slice(unlabelled);
    const [header, ...rows] = page.document.querySelectorAll(table + ' tr').map(cells);
    assert.ok(rows.length > 3);
    for (const row of rows) {
      assert.deepEqual(row.map((cell) => cell.getAttribute('data-label')), header.map((cell) => cell.textContent), table);
      assert.deepEqual(row.map((cell) => cell.getAttribute('class')), header.map((cell) => cell.getAttribute('class')), table);
    }
  }
  assert.deepEqual(page.document.querySelectorAll('#simBe thead .num').map((cell) => cell.textContent), ['sim.be.always', 'sim.be.perRun', 'sim.be.runs', 'sim.be.max']);
  assert.deepEqual(page.document.querySelectorAll('#simTable thead .num').map((cell) => cell.textContent), ['sim.col.month', 'sim.col.year', 'sim.col.util']);
});
