/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
import path from 'node:path';
import {JS_DIR} from './helpers/load.mjs';

test('time axis links zoom, including after a dispatch throws', () => {
  const handlers = {};
  let fail = true;
  const calls = [];
  const instances = {usage: {on(name, fn) { handlers.usage = fn; }}, graphChart: {
    on(name, fn) { handlers.graph = fn; }, dispatchAction(action) { calls.push(action); if (fail) throw Error('dispatch'); }
  }};
  const context = vm.createContext({Theme: {colors: () => ({line: 'line', muted: 'muted'})}, Fmt: {dur() {}}, ChartStyle: {axis: (f, extra) => extra}});
  const source = fs.readFileSync(path.join(JS_DIR, 'charts/time-axis.js'), 'utf8');
  const {ChartTimeAxis} = vm.runInContext(source + '\n;({ChartTimeAxis})', context);
  const time = ChartTimeAxis.create(id => instances[id]);
  const f = {root: 16, w: 800, narrow: false, text: 14};
  time.setTimeSpan(120);
  assert.equal(time.timeAxis(f).max, 120);
  assert.equal(time.timeFrame(f).left, 208);
  time.linkZoom('usage');
  assert.throws(() => handlers.usage({start: 10, end: 70}), /dispatch/);
  fail = false;
  handlers.usage({batch: [{start: 20, end: 60}]});
  assert.equal(calls.length, 2);
  assert.equal(time.timeZoom(f)[0].start, 20);
  assert.equal(time.timeZoom(f)[1].end, 60);
});
