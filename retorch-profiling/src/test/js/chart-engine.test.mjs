/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
import {JS_DIR} from './helpers/load.mjs';
import path from 'node:path';

test('engine replaces instances, preserves tooltip defaults and disposes safely', () => {
  const charts = [];
  const node = {clientWidth: 800, style: {}, setAttribute() {}};
  const context = vm.createContext({document: {documentElement: {}, getElementById: () => node}, window: {innerWidth: 800},
    getComputedStyle: () => ({fontSize: '16px'}), Theme: {colors: () => ({muted: 'muted', card: 'card', line: 'line', fg: 'fg'})}});
  const source = ['charts/style.js', 'charts/engine.js'].map(f => fs.readFileSync(path.join(JS_DIR, f), 'utf8')).join('\n');
  const {ChartEngine} = vm.runInContext(source + '\n;({ChartEngine})', context);
  const engine = ChartEngine.create({init() {
    const chart = {actions: [], dispatchAction(action) { this.actions.push(action.type); }, dispose() { this.disposed = true; },
      setOption(option) { this.option = option; }, resize() { this.resized = true; }};
    charts.push(chart); return chart;
  }});
  engine.mk('x', {tooltip: {trigger: 'axis', textStyle: {fontWeight: 'bold'}}}, 'description');
  assert.equal(engine.get('x'), charts[0]);
  assert.equal(charts[0].option.tooltip.textStyle.fontWeight, 'bold');
  assert.equal(charts[0].option.tooltip.trigger, 'axis');
  assert.equal(charts[0].option.tooltip.backgroundColor, 'card');
  assert.equal(charts[0].option.tooltip.textStyle.color, 'fg');
  engine.mk('x', {}, 'description');
  assert.deepEqual(charts[0].actions, ['hideTip']);
  assert.equal(charts[0].disposed, true);
  engine.resizeAll();
  assert.equal(charts[1].resized, true);
  engine.dispose('x');
  assert.equal(charts[1].disposed, true);
  assert.equal(engine.get('x'), undefined);
});
