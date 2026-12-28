/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {load} from './helpers/load.mjs';

const {ViewModels} = load(['controller/view-models.js'], ['ViewModels']);
test('visible alternatives are sorted once per filters and sort state', () => {
  let sorts = 0;
  const state = {filters: {}, sort: 'cost'};
  const profile = {alternatives: () => [{id: 'a'}], sorted: list => { sorts++; return list; }};
  const models = ViewModels.create({data: {}, profile, context: {}, state: () => state, act() {}});
  assert.equal(models.visibleAlternatives()[0].id, 'a');
  models.visibleAlternatives();
  assert.equal(sorts, 1);
  state.filters = {};
  models.visibleAlternatives();
  assert.equal(sorts, 2);
});

test('the panel and graph share durations and the panel aggregates only the selected job', () => {
  const {Profile} = load(['model/cost-analysis.js', 'model/execution-graph.js', 'model/storage-analysis.js', 'model/profile.js'], ['Profile']);
  const container = {image: 'img', imageGb: 3, layerGb: 1, volumeGb: 0, peakCpu: 1, peakMemGb: 2};
  const data = {meta: {phases: ['p2', 'p1']}, graph: {nodes: [
    {id: 't', stage: 1, startSec: 0, execSec: 6, containers: [container, container], predecessors: []},
    {id: 'u', stage: 2, predecessors: ['t']}
  ]}, alternatives: [{id: 'a', provider: 'P', kind: 'VM', label: 'A', items: [
    {tjob: 't', phase: 'p1', cost: 1}, {tjob: 't', phase: 'p1', cost: 2}, {tjob: 'u', phase: 'p2', cost: 9}
  ]}]};
  const state = {node: 't', selectedAlt: 'a'};
  const models = ViewModels.create({data, profile: Profile.create(data), state: () => state});
  const panel = models.panel();
  assert.equal(panel.duration, 6);
  assert.equal(models.graph().layout.rows[0].duration, panel.duration);
  assert.deepEqual({...panel.containerTotals}, {peakCpu: 2, peakMemGb: 4, storageGb: 5});
  assert.deepEqual(JSON.parse(JSON.stringify(panel.cost)), {total: 3, rows: [{phase: 'p2', cost: 0}, {phase: 'p1', cost: 3}]});
  state.node = 'u';
  assert.equal(models.panel().measured, false);
  assert.equal(models.panel().duration, null);
  state.node = null;
  assert.equal(models.panel().node, null);
});
