/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {load, plain} from './helpers/load.mjs';
import {ctx} from './helpers/ctx.mjs';

const {State} = load(['model/simulation.js', 'model/state.js'], ['State']);
const SIM = {runs: 4, days: 22, pattern: 'perRun', hours: 10, disc: 0, buy: 'od'};

test('the initial state selects the first alternative, compares the cheapest and filters nothing', () => {
  assert.deepEqual(plain(State.create(ctx).get()), {lang: 'en', theme: 'auto', selectedAlt: 'Azure/westeurope/D2s', node: null, showOver: true, metric: 'usd', sort: 'cost',
    cmpGroup: 'phase', group: 'phase', contMetric: 'storage', compared: ['Azure/westeurope/D2s', 'Fargate'], filters: {offProviders: [], kind: '', region: ''}, sim: SIM});
  const empty = State.create({}).get();
  assert.deepEqual([empty.lang, empty.selectedAlt, plain(empty.compared)], ['en', null, []]);
  assert.equal(State.create({...ctx, lang: 'fr'}).get().lang, 'fr');
});

test('an update merges the valid values, returns the keys that changed and leaves the previous state as it was', () => {
  const store = State.create(ctx);
  const first = store.get();
  assert.deepEqual(plain(store.update({sort: 'provider', metric: 'usd', node: 'tjoba'})), ['node', 'sort']);
  assert.deepEqual(plain(store.update({sort: 'provider'})), []);
  store.update({filters: {kind: 'VM', region: 'eu-west-1'}, sim: {runs: 9}, compared: ['Fargate', 'nope', 'Azure/westeurope/D4s', 'Fargate']});
  assert.equal(first.filters.kind, '');
  const second = store.get();
  assert.deepEqual(plain(store.update({filters: {region: '', offProviders: ['AWS']}, node: null})), ['node', 'filters']);
  assert.deepEqual(plain(store.get().filters), {offProviders: ['AWS'], kind: 'VM', region: ''});
  assert.deepEqual(plain(store.get().sim), {...SIM, runs: 9});
  assert.deepEqual(plain(store.get().compared), ['Azure/westeurope/D4s', 'Fargate']);
  assert.equal(store.get().sim, second.sim, 'what does not change is the same object');
  store.update({filters: {kind: ''}, sim: {pattern: 'hours', buy: '1-NO_UPFRONT'}, group: 'object'});
  store.update({sim: {pattern: 'perRun', buy: 'od'}, group: 'phase'});
  assert.deepEqual([plain(store.get().filters).kind, plain(store.get().sim), store.get().group], ['', {...SIM, runs: 9}, 'phase']);
  assert.throws(() => store.get().filters.offProviders.push('AWS'), {name: 'TypeError'});
});

test('an update ignores unknown keys, unknown names and values of another type', () => {
  const store = State.create(ctx);
  store.update({filters: {offProviders: ['Azure']}});
  const before = store.get();
  for (const patch of [undefined, {unknown: 1}, {selectedAlt: 'nope', node: 'nope', sort: 'size', metric: 'eur', cmpGroup: 'x', group: 'y', contMetric: 'z', lang: 'it', theme: 'blue', showOver: 'yes', compared: 'Fargate'},
    {filters: {kind: 'GPU', region: 'mars', offProviders: 'AWS'}, sim: {pattern: 'x', buy: 'nope'}}, {filters: 'VM', sim: 3}]) {
    assert.deepEqual(plain(store.update(patch)), []);
  }
  assert.equal(store.get(), before);
});

test('a number of the projection is a complete decimal number inside its limits', () => {
  const runs = (value) => plain(State.sanitize({sim: {runs: value}}, ctx).sim).runs;
  for (const value of ['', '  ', '3abc', 'x3', null, false, [], [5], {}, Infinity, '0x10', '1e', '--1', '.', 0, 1000.5]) { assert.equal(runs(value), undefined, String(value)); }
  assert.deepEqual([0.1, 1000, '12.75', ' .25 ', '+7.', '2.5e+01', '1500e-2', '1e2'].map(runs), [0.1, 1000, 12.75, 0.25, 7, 25, 15, 100]);
});
