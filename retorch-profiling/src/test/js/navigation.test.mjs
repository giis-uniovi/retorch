/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {load} from './helpers/load.mjs';
import {ctx} from './helpers/ctx.mjs';

const {State, Navigation, window} = load(['model/simulation.js', 'model/state.js', 'model/hash.js', 'controller/navigation.js'], ['State', 'Navigation', 'window']);
test('navigation resolves defaults, preserves preferences and writes the current state', () => {
  const store = State.create(ctx);
  const nav = Navigation.create({state: () => store.get(), context: ctx});
  window.location.hash = '#runs=3abc&sort=over';
  const state = nav.read({lang: 'fr', theme: 'dark'});
  assert.equal(state.sim.runs, State.defaults(ctx).sim.runs);
  assert.equal(state.sort, 'over');
  assert.equal(state.lang, 'fr');
  store.update(state);
  let result;
  window.history.replaceState = (_state, _title, url) => { result = url; };
  nav.write();
  assert.match(result, /sort=over/);
  assert.match(result, /lang=fr/);
});
