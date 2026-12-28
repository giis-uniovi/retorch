/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import {JS_DIR} from './helpers/load.mjs';

test('panel uses prepared measurements and cost, including partial cost render', () => {
  const box = {};
  const root = {querySelectorAll: () => []};
  const context = vm.createContext({
    View: {$: (el, id) => id === 'graphCost' ? box : null},
    I18n: {t: (key, vars) => key + (vars ? JSON.stringify(vars) : '')},
    Fmt: {num: String, usd: v => '$' + v, dur: v => v + 's', orDash: (v, fn) => v == null ? '-' : fn(v)},
    Theme: {colors: () => ({phase: {setup: 'red'}})}, Icons: {both: () => ''},
    Charts: {dispose() {}, resize() {}}
  });
  const source = ['html.js', 'views/panel.js'].map(f => fs.readFileSync(path.join(JS_DIR, f), 'utf8')).join('\n');
  const {PanelView} = vm.runInContext(source + '\n;({PanelView})', context);
  const model = {node: {id: 'job', stage: 1, predecessors: [], resources: [], tests: [],
    containers: [{name: 'c', peakCpu: 1, peakMemGb: 2, storageGb: 3}]},
    cost: {total: 9, rows: [{phase: 'setup', cost: 9}, {phase: 'empty', cost: 0}]},
    duration: 42, measured: false, containerTotals: {peakCpu: 11, peakMemGb: 12, storageGb: 13}};
  PanelView.mount(root);
  PanelView.render(model);
  assert.match(root.innerHTML, /42s/);
  assert.match(root.innerHTML, /graph.noData/);
  assert.match(root.innerHTML, /11 vCPU/);
  assert.match(root.innerHTML, /13 GB/);
  assert.match(root.innerHTML, /\$9/);
  assert.doesNotMatch(root.innerHTML, /phase.empty/);
  PanelView.renderCost({...model, cost: {total: 0, rows: []}});
  assert.match(box.innerHTML, /graph.noCost/);
});
