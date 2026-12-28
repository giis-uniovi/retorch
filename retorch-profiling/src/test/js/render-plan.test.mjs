/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {load} from './helpers/load.mjs';

const {RenderPlan} = load(['controller/render-plan.js'], ['RenderPlan']);
test('render plans are ordered, deduplicated and favor a full panel', () => {
  assert.deepEqual(Array.from(RenderPlan.plan(['selectedAlt', 'node', 'contMetric', 'selectedAlt'])),
    ['graph', 'panel', 'table', 'detail']);
  assert.deepEqual(Array.from(RenderPlan.plan(['selectedAlt', 'compared'], ['table'])), ['panelCost', 'compare', 'detail']);
  assert.deepEqual(Array.from(RenderPlan.units(['panel', 'panelChart'], ['panel'])), ['panelChart']);
});
