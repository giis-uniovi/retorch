/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {load} from './helpers/load.mjs';

const {ControllerActions} = load(['controller/actions.js'], ['ControllerActions']);
test('delegated actions form patches and ignore other event types', () => {
  const calls = [];
  const state = {filters: {offProviders: ['a']}, compared: ['a']};
  const actions = ControllerActions.create({state: () => state, act: (...args) => calls.push(args), context: {altIds: ['a', 'b'], cheapestIds: ['a']}});
  const target = {value: 'b', checked: false, getAttribute: name => ({'data-act': 'provider'}[name]), closest() { return this; }};
  actions.onEvent({type: 'change', target});
  assert.deepEqual(JSON.parse(JSON.stringify(calls[0][0])), {filters: {offProviders: ['a', 'b']}});
  actions.onEvent({type: 'click', target});
  assert.equal(calls.length, 1);
});
