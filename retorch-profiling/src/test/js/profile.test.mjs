/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {load, plain} from './helpers/load.mjs';

const {Profile} = load(['model/cost-analysis.js', 'model/execution-graph.js', 'model/storage-analysis.js', 'model/profile.js'], ['Profile']);
const meta = {phases: ['setup', 'run', 'oversubscription'], kinds: ['VM', 'CONTAINER', 'BROWSER_SERVICE'], objects: ['storage', 'compute']};
const item = (object, tjob, phase, cost) => ({object, tjob, phase, cost});
const alt = (id, provider, kind, region, items) => ({id, provider, kind, label: id, region, items, total: items.reduce((s, i) => s + i.cost, 0)});
const ids = (list) => plain(list.map((a) => a.id));

const A = alt('a', 'Azure', 'VM', 'r2', [item('storage', 't2', 'setup', 0.5), item('compute', 't2', 'run', 2), item('compute', 't1', 'run', 1), item('compute', 't1', 'oversubscription', 1)]);
const B = alt('b', 'AWS', 'BROWSER_SERVICE', 'r3', [item('compute', 't1', 'run', 9)]);
const C = alt('c', 'AWS', 'VM', 'r1', [item('compute', 't3', 'setup', 1), item('compute', 't1', 'run', 2), item('compute', 't1', 'oversubscription', 2)]);
const D = alt('d', 'AWS', 'VM', 'r1', [item('compute', 't1', 'run', 3)]);

test('the costs of an alternative are split by phase, object and TJob', () => {
  const p = Profile.create({meta, alternatives: [A, B, C]});
  assert.deepEqual(plain(p.costBy(A, 'phase')), [{key: 'setup', cost: 0.5}, {key: 'run', cost: 3}, {key: 'oversubscription', cost: 1}]);
  assert.deepEqual(plain(p.costBy(A, 'object')), [{key: 'storage', cost: 0.5}, {key: 'compute', cost: 4}]);
  assert.deepEqual(plain(p.costBy(A, 'tjob')), [{key: 't1', cost: 2}, {key: 't2', cost: 2.5}]);
  assert.deepEqual(plain(p.matrix(A, 'tjob', 'phase', ['t1', 't2'], ['setup', 'run', 'none'])), {rows: ['t1', 't2'], cols: ['setup', 'run', 'none'], values: [[0, 0.5], [1, 2], [0, 0]]});
  assert.deepEqual(plain(p.costTable([C, A], 'tjob')), {keys: ['t1', 't2', 't3'], values: {t1: [4, 2], t2: [0, 2.5], t3: [1, 0]}});
  assert.deepEqual(plain(p.tjobCost(A, 't1')), {total: 2, rows: [{phase: 'setup', cost: 0}, {phase: 'run', cost: 1}, {phase: 'oversubscription', cost: 1}]});
  assert.equal(p.tjobCost(null, 't1').total, 0);
  assert.deepEqual([plain(p.tjobItems(A, 't1')), plain(p.tjobItems(null, 't1'))], [A.items.slice(2), []]);
});

test('the alternatives are filtered, sorted, named and compared with the cheapest one', () => {
  const p = Profile.create({meta, alternatives: [B, C, A, D]});
  assert.deepEqual([{offProviders: ['AWS']}, {kind: 'BROWSER_SERVICE'}, {region: 'r1'}, undefined].map((filter) => ids(p.alternatives(filter))), [['a'], ['b'], ['c', 'd'], ['b', 'c', 'a', 'd']]);
  assert.deepEqual(['cost', 'provider', 'over', 'unknown'].map((order) => ids(p.sorted(p.all(), order))), [['d', 'a', 'c', 'b'], ['d', 'c', 'b', 'a'], ['c', 'a', 'b', 'd'], ['d', 'a', 'c', 'b']]);
  assert.deepEqual(ids(p.cheapest(2)), ['d', 'a']);
  assert.deepEqual(ids(p.all()), ['b', 'c', 'a', 'd'], 'the lists are not changed');
  assert.deepEqual([p.providers(), p.regions(), p.kinds()].map(plain), [['AWS', 'Azure'], ['r1', 'r2', 'r3'], ['VM', 'BROWSER_SERVICE']]);
  assert.equal(p.label(A), 'Azure · a');
  assert.equal(Profile.create({meta, alternatives: [D, A, {...A, region: 'r1'}]}).label(D), 'AWS · d [r1]', 'the region tells apart the VMs of a provider with several');
  const row = (used, over, a) => ({label: p.label(a), provider: a.provider, kind: a.kind, used, over});
  assert.deepEqual(plain(p.chartRows([A, D], {showOver: true, metric: 'pct'})), [row(350 / 3, 100 / 3, A), row(100, 0, D)]);
  assert.deepEqual(plain(p.chartRows([C, A], {showOver: false, metric: 'usd'})), [row(3, 0, C), row(3.5, 0, A)]);
  const free = alt('free', 'AWS', 'VM', 'r1', []);
  assert.deepEqual(plain(p.chartRows([free, D], {showOver: true, metric: 'pct'})), [row(0, 0, free), row(3, 0, D)]);
});

test('the execution graph orders the TJobs by stage and start, and one without measurements goes after its predecessors', () => {
  const node = (id, stage, startSec, execSec, predecessors = []) => ({id, stage, startSec, setupSec: null, execSec, teardownSec: null, predecessors});
  const nodes = [node('none', 2, null, null, ['b', 'a', 'gone']), node('c', 2, 0, 5), node('b', 1, 10, 40), node('z', 1, 3, 7), node('a', 1, 3, 7), node('half', 1, 4, null), node('alone', 3, null, 9), node('bee', 3, null, 9)];
  const p = Profile.create({meta, alternatives: [], graph: {nodes}});
  assert.deepEqual(plain(p.ganttLayout().rows.map((r) => [r.row, r.node.id, r.start, r.end, r.noData, r.duration])),
    [[0, 'a', 3, 10, false, 7], [1, 'z', 3, 10, false, 7], [2, 'half', 0, 1.5, true, null], [3, 'b', 10, 50, false, 40], [4, 'c', 0, 5, false, 5], [5, 'none', 50, 51.5, true, null],
      [6, 'alone', 0, 1.5, true, 9], [7, 'bee', 0, 1.5, true, 9]]);
  assert.equal(p.span(), 51.5, 'the placeholder after the last TJob is inside the axis');
  assert.equal(p.ganttLayout().longest, 50);
  assert.deepEqual([p.node('b').execSec, p.node('gone'), nodes[0].id], [40, null, 'none']);
  assert.deepEqual([null, {nodes: []}].map((graph) => Profile.create({meta, alternatives: [], graph}).span()), [0, 1]);
});

test('the storage of a TJob counts each image once with its largest size, and each unnamed image', () => {
  const container = (image, imageGb) => ({image, imageGb, layerGb: 1, volumeGb: 0.5, peakCpu: 2, peakMemGb: 3});
  const p = Profile.create({meta, alternatives: []});
  assert.deepEqual(plain(p.containerTotals([container('app', 2), container('app', 5), container('app', 4), container('', 3), container('', 4)])), {peakCpu: 10, peakMemGb: 15, storageGb: 19.5});
});
