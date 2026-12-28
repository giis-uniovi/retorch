/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {load} from './helpers/load.mjs';

const {SimulatorForm} = load(['i18n.js', 'format.js', 'html.js', 'views/common.js', 'model/simulation.js',
  'views/simulator/results.js', 'views/simulator/form.js'], ['SimulatorForm']);

function element(id, value = '') {
  const attrs = {};
  return {id, value, hidden: false, textContent: '', innerHTML: '',
    setAttribute(k, v) { attrs[k] = v; }, getAttribute(k) { return attrs[k] || null; },
    removeAttribute(k) { delete attrs[k]; }};
}

test('invalid input stays visible and accessible while its value is clamped', () => {
  const fields = {};
  for (const [id, value] of [['simRuns', '2000'], ['simDays', '22'], ['simHours', '10'], ['simDisc', '0'], ['simBuy', 'od']]) {
    fields[id] = element(id, value);
    fields[id + 'Err'] = element(id + 'Err');
  }
  fields.simHoursField = element('simHoursField');
  const radio = {value: 'hours', checked: true};
  const root = {querySelector(s) { return s.startsWith('#') ? fields[s.slice(1)] : radio; }};
  SimulatorForm.mount(root);
  const values = SimulatorForm.read();
  assert.equal(values.runs, 1000);
  assert.equal(fields.simRuns.getAttribute('aria-invalid'), 'true');
  assert.equal(fields.simRuns.getAttribute('aria-describedby'), 'simRunsErr');
  assert.equal(fields.simRunsErr.hidden, false);
  assert.equal(fields.simHoursField.hidden, false);
  SimulatorForm.sync({sim: values, buyKeys: ['od']});
  assert.equal(fields.simRuns.value, '2000');
  fields.simRuns.value = '5';
  SimulatorForm.read();
  assert.equal(fields.simRuns.getAttribute('aria-invalid'), 'false');
  assert.equal(fields.simRuns.getAttribute('aria-describedby'), null);
  assert.equal(fields.simRunsErr.hidden, true);
});
