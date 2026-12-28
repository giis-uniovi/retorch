/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {load} from './helpers/load.mjs';

const {ExecutionGraph} = load(['model/execution-graph.js'], ['ExecutionGraph']);
test('placeholder follows its measured predecessor', () => {
  const nodes = [{id: 'a', stage: 0, startSec: 0, setupSec: 2, predecessors: []},
    {id: 'b', stage: 1, startSec: null, predecessors: ['a']}];
  const layout = ExecutionGraph.ganttLayout(nodes);
  assert.equal(layout.byId.b.start, 2);
  assert.equal(layout.byId.b.end, 2.06);
});
