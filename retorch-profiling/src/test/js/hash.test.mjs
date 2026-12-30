/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {load, plain} from './helpers/load.mjs';
import {ctx} from './helpers/ctx.mjs';

const {State, Hash} = load(['model/simulation.js', 'model/state.js', 'model/hash.js'], ['State', 'Hash']);

/* The link of the default state with this patch, after checking that reading it gives the same state. */
const link = (patch) => {
  const store = State.create(ctx);
  store.update(patch);
  const text = Hash.serialize(store.get(), ctx);
  const again = State.create(ctx);
  again.update(State.resolve(Hash.parse('#' + text, ctx), ctx, {}));
  assert.deepEqual(plain(again.get()), plain(store.get()), text);
  return Object.fromEntries(new URLSearchParams(text));
};

test('the link has every key of the state and gives the state back', () => {
  assert.deepEqual(link({lang: 'fr', theme: 'dark', selectedAlt: 'AWS/eu-west-1/m5.large', node: 'tjobb', showOver: false, metric: 'pct', sort: 'provider',
    cmpGroup: 'tjob', group: 'object', contMetric: 'cpu', compared: ['Azure/westeurope/D4s', 'x,y%z'],
    filters: {offProviders: ['Azure', 'AWS'], kind: 'VM', region: 'westeurope'},
    sim: {runs: 7.5, days: 20, pattern: 'hours', hours: 8, disc: 10, buy: '3-ALL_UPFRONT'}}),
  {lang: 'fr', theme: 'dark', alt: 'AWS/eu-west-1/m5.large', node: 'tjobb', over: '0', metric: 'pct', sort: 'provider', cmpgroup: 'tjob', group: 'object', cont: 'cpu',
    cmpids: 'Azure/westeurope/D4s,x%2Cy%25z', noprov: 'Azure,AWS', kind: 'VM', region: 'westeurope',
    runs: '7.5', days: '20', pattern: 'hours', hours: '8', disc: '10', buy: '3-ALL_UPFRONT'});
});

test('the link only says what is not the default, and the comparison in the shortest way', () => {
  assert.deepEqual(link({}), {});
  assert.deepEqual(link({sim: {runs: 9}}), {runs: '9'});
  assert.deepEqual(link({compared: ctx.altIds}), {cmp: 'all'});
  assert.deepEqual(link({compared: []}), {cmp: 'none'});
  assert.deepEqual(plain(Hash.parse('#cmp=cheapest&over=1', ctx)), {showOver: true, compared: ctx.cheapestIds});
});

test('a link with unknown keys, invalid values or bad escapes keeps only what is valid', () => {
  const read = (hash) => plain(Hash.parse(hash, ctx));
  assert.deepEqual(read('#lang=it&theme=blue&alt=nope&node=nope&metric=eur&sort=size&cmpgroup=x&cmp=few&runs=0&days=99&hours=abc&disc=-5&pattern=never&buy=nope&kind=GPU&region=mars&noprov=Oracle&zzz=1'),
    {filters: {offProviders: []}, sim: {}});
  assert.deepEqual(read('#sort=over&over=2&cmpids=%25E0%25A4%25A&noprov=%25'), {sort: 'over'});
  assert.deepEqual(read('cmpids=&runs=3.25&days=3abc'), {compared: [], sim: {runs: 3.25}});
  assert.deepEqual([read(''), read(undefined)], [{}, {}]);
});
