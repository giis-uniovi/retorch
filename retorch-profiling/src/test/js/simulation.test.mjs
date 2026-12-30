/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {load, plain} from './helpers/load.mjs';

const {Simulation, ViewModels} = load(['model/simulation.js', 'controller/view-models.js'], ['Simulation', 'ViewModels']);
const item = (object, cost) => ({object, tjob: 'a', phase: 'tjob-testexec', cost});
const vm = {id: 'vm', kind: 'VM', hourlyPrice: 1, total: 0.5, items: [item('compute', 0.375), item('storage', 0.125)], reservations: [{termYears: 1, payment: 'ALL_UPFRONT', effectiveHourly: 0.25}]};
const service = {id: 'service', kind: 'CONTAINER', hourlyPrice: 0, total: 0.25, items: [item('compute', 0.25)]};

test('one scan per alternative serves the table, curves and break-even rows for each calculation', () => {
  const scans = [0, 0];
  const alternatives = [vm, service].map((alt, index) => ({
    ...alt, get items() { scans[index]++; return alt.items; }
  }));
  const views = ViewModels.create({data: {alternatives, durationSec: 317}, profile: {label: alt => alt.id},
    context: {buyKeys: []}, state: () => ({sim: Simulation.DEFAULTS}), simulation: Simulation});
  const result = views.sim();
  assert.equal(result.chart.series.length, 2);
  assert.equal(result.breakEven.length, 1);
  assert.deepEqual(scans, [1, 1]);
  views.sim();
  assert.deepEqual(scans, [2, 2]);
});

const params = (changes) => ({runs: 10, days: 20, pattern: 'perRun', hours: 10, disc: 50, buy: 'od', ...changes});

test('the monthly cost depends on the pattern and on the reservation, and the best alternative is the cheapest that fits', () => {
  const projected = (changes, seconds = 3600) => {
    const [row] = Simulation.compute([vm], seconds, params(changes)).rows;
    return [row.mode, row.monthly, row.util, row.fits, row.missing];
  };
  assert.deepEqual(projected({}), ['perRun', 62.5, null, true, false]); // 200 runs x (0.375 / 2 + 0.125)
  assert.deepEqual(projected({pattern: 'always'}), ['od24', 456.25, 10 / 24, true, false]); // 730 h x (1 / 2 + 0.125)
  assert.deepEqual(projected({pattern: 'hours'}), ['odHours', 191.25, 1, true, false]); // 200 h x 1 / 2 + 730 h x 0.125
  assert.deepEqual(projected({pattern: 'hours', buy: '1-ALL_UPFRONT'}), ['res', 273.75, 1, true, false]); // 730 h x (0.25 + 0.125)
  assert.deepEqual(projected({pattern: 'always', buy: '3-NO_UPFRONT'}), ['od24', 456.25, 10 / 24, true, true]);
  assert.deepEqual(projected({pattern: 'hours', hours: 0.5}).slice(2, 4), [20, false]);
  assert.deepEqual(projected({pattern: 'always'}, 0).slice(0, 3), ['od24', 365, 0]);
  assert.deepEqual(['perRun', 'always'].map((pattern) => plain(Simulation.compute([vm, service], 3600, params({pattern})).rows.map((r) => [r.alt.id, r.mode, r.monthly]))),
    [[['service', 'perRun', 25], ['vm', 'perRun', 62.5]], [['service', 'perUse', 25], ['vm', 'od24', 456.25]]]);
  const cheapButFull = {...vm, id: 'full', hourlyPrice: 0, items: []};
  assert.equal(Simulation.compute([cheapButFull, service], 3600, params({pattern: 'hours', hours: 1})).best.alt.id, 'service');
  assert.equal(Simulation.compute([cheapButFull], 3600, params({pattern: 'hours', hours: 1})).best.alt.id, 'full', 'the cheapest when none fits');
});

test('the break-even is the runs per day that cost as much as the machine always on, if it can run them', () => {
  const evenAt = (changes, seconds = 3600) => { const [row] = Simulation.breakEvenRows([service, vm], seconds, params(changes)); return [row.always, row.perRun, row.runs, row.max, row.priced, row.verdict]; };
  const cheap = {buy: '1-ALL_UPFRONT', days: 30, disc: 0}; // 273.75 / (30 x 0.5)
  assert.deepEqual(evenAt({...cheap, runs: 18.25}), [273.75, 0.5, 18.25, 24, true, 'yes']);
  assert.deepEqual(evenAt({...cheap, runs: 18}).slice(-1), ['not']);
  assert.deepEqual(evenAt({}).slice(2), [73, 24, true, 'never']); // 456.25 / (20 x 0.3125)
  assert.deepEqual(evenAt({buy: '3-NO_UPFRONT'}).slice(4), [false, 'never']);
  assert.deepEqual(evenAt({days: 0}, 0).slice(0, 4), [365, 0.3125, Infinity, Infinity]);
  const dearer = {...vm, id: 'dearer', hourlyPrice: 3};
  assert.deepEqual(Simulation.breakEvenRows([dearer, service, vm], 3600, params()).map((r) => r.alt.id).join(), 'vm,dearer');
});

test('the axis of the chart covers the runs of a day and the inputs keep their limits', () => {
  const axis = (runs, cap) => Simulation.runAxis({runs}, cap);
  assert.deepEqual([axis(4, 24), axis(4, 1), axis(4, 5000), axis(100, 5000), axis(101, 24), axis(1000, 24)], [24, 5, 100, 100, 122, 1000]);
  assert.deepEqual(plain(Simulation.range(3)), [1, 2, 3]);
  assert.deepEqual(['abc', '', '0', '2.5', 40, Infinity].map((value) => [Simulation.clamp('days', value), Simulation.inRange('days', value)]),
    [[22, false], [22, false], [1, false], [2.5, true], [31, false], [22, false]]);
  const offers = (...list) => ({reservations: list.map(([termYears, payment]) => ({termYears, payment}))});
  assert.deepEqual(plain(Simulation.reservationKeys([offers([1, 'NO_UPFRONT'], [3, 'ALL_UPFRONT'], [3, 'NO_UPFRONT']), {}, offers([1, 'ALL_UPFRONT'], [3, 'ALL_UPFRONT'])])),
    ['1-NO_UPFRONT', '1-ALL_UPFRONT', '3-NO_UPFRONT', '3-ALL_UPFRONT']);
});
