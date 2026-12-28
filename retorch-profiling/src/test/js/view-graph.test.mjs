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

test('graph uses prepared row duration in list and tooltip', () => {
  const list = {querySelectorAll: () => []};
  const hint = {};
  let option;
  const chart = {off() {}, on() {}, getZr: () => ({on() {}})};
  const context = vm.createContext({
    View: {$: (root, id) => id === 'tjobList' ? list : hint},
    I18n: {t: key => key, lang: () => 'en'},
    Fmt: {dur: v => v + 's', orDash: (v, fn) => v == null ? '-' : fn(v), PHASE_PATTERNS: {}},
    Theme: {colors: () => ({phase: {}})},
    Charts: {fonts: () => ({root: 16}), setHeight() {}, timeFrame: () => ({left: 100, right: 20}),
      mk: (id, opts) => { option = opts; return chart; }, legend: () => ({}), timeAxis: () => ({}),
      axis: () => ({}), timeZoom: () => [], decal: () => ({}), linkZoom() {}, describe() {}, resize() {}}
  });
  const source = ['html.js', 'views/graph.js'].map(f => fs.readFileSync(path.join(JS_DIR, f), 'utf8')).join('\n');
  const {GraphView} = vm.runInContext(source + '\n;({GraphView})', context);
  const row = {node: {id: 'job', stage: 1}, row: 0, start: 5, end: 9, setup: 1, exec: 2, tear: 1, duration: 42, noData: false};
  GraphView.mount({});
  GraphView.render({layout: {rows: [row], byId: {job: row}, longest: 9}, nodeId: null, onSelect() {}});
  assert.match(list.innerHTML, /42s/);
  assert.match(option.tooltip.formatter({seriesType: 'custom', data: [0, 0, 0, 0, 0, 'job']}), /42s/);
});
