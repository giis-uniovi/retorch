/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {load} from './helpers/load.mjs';

const {CostAnalysis} = load(['model/cost-analysis.js'], ['CostAnalysis']);
test('cost splits retain metadata order and zero matrix cells', () => {
  const costs = CostAnalysis.create({phases: ['p2', 'p1'], objects: ['compute']});
  const a = {items: [{phase: 'p1', object: 'compute', tjob: 't', cost: 2}]};
  assert.deepEqual(JSON.parse(JSON.stringify(costs.costBy(a, 'phase'))), [{key: 'p1', cost: 2}]);
  assert.deepEqual(JSON.parse(JSON.stringify(costs.matrix(a, 'tjob', 'phase', ['t', 'missing'], ['p1']).values)), [[2, 0]]);
});
