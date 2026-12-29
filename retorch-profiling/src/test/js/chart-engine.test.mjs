/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {load} from './helpers/load.mjs';

test('engine replaces instances, preserves tooltip defaults and disposes safely', () => {
  const charts = [];
  const node = {clientWidth: 800, style: {}, setAttribute() {}};
  const {ChartEngine} = load(['charts/style.js', 'charts/engine.js'], ['ChartEngine'], {globals: {
    document: {documentElement: {}, getElementById: () => node}, window: {innerWidth: 800},
    Theme: {colors: () => ({muted: 'muted', card: 'card', line: 'line', fg: 'fg'})}}});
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
