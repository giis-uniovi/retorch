/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {load} from './helpers/load.mjs';

test('graph uses prepared row duration in list and tooltip', () => {
  const list = {querySelectorAll: () => []};
  const hint = {};
  let option;
  const chart = {off() {}, on() {}, getZr: () => ({on() {}})};
  const {GraphView} = load(['html.js', 'views/graph.js'], ['GraphView'], {globals: {
    View: {$: (root, id) => id === 'tjobList' ? list : hint},
    I18n: {t: key => key, lang: () => 'en'},
    Fmt: {dur: v => v + 's', orDash: (v, fn) => v == null ? '-' : fn(v)},
    Theme: {colors: () => ({phase: {}})},
    Charts: {PHASE_PATTERNS: {}, fonts: () => ({root: 16}), setHeight() {}, timeFrame: () => ({left: 100, right: 20}),
      mk: (id, opts) => { option = opts; return chart; }, legend: () => ({}), timeAxis: () => ({}),
      axis: () => ({}), timeZoom: () => [], decal: () => ({}), linkZoom() {}, describe() {}, resize() {}}
  }});
  const row = {node: {id: 'job', stage: 1}, row: 0, start: 5, end: 9, setup: 1, exec: 2, tear: 1, duration: 42, noData: false};
  GraphView.mount({});
  GraphView.render({layout: {rows: [row], byId: {job: row}, longest: 9}, nodeId: null, onSelect() {}});
  assert.match(list.innerHTML, /42s/);
  assert.match(option.tooltip.formatter({seriesType: 'custom', data: [0, 0, 0, 0, 0, 'job']}), /42s/);
});
