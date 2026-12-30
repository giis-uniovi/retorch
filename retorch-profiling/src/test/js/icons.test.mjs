/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {load, plain} from './helpers/load.mjs';

const svg = (...fills) => '<svg>' + fills.map((fill) => `<path fill="${fill}"/>`).join('') + '</svg>';
const AWS = svg('#252f3e', '#ff9900');
const VM = svg('#5288c8');
const BLOCK = {providers: {AWS, Azure: svg('#0c59a2')}, kinds: {VM}, app: ` ${svg('#222222')} `};
const FG = '#e8eaf0';
const page = (block) => load(['html.js', 'theme.js', 'icons.js'], ['Theme', 'Icons'], {vars: {'--fg': FG}, elements: {icons: block && {textContent: JSON.stringify(block)}}});
const uri = (text) => 'data:image/svg+xml,' + encodeURIComponent(text);
const image = (text) => `<img class="prov-icon" src="${uri(text)}" alt="" width="16" height="16">`;

test('an alternative has the decorative icons of its provider and its kind, and the application its logo with its name', () => {
  const {Icons} = page(BLOCK);
  assert.equal(String(Icons.both('AWS', 'VM')), image(AWS) + image(VM));
  assert.equal(String(Icons.both('VM', 'AWS')), '', 'a kind is not a provider');
  assert.equal(String(Icons.img('AWS')) + Icons.kindImg('VM'), image(AWS) + image(VM));
  assert.deepEqual([Icons.uri('AWS'), Icons.kindUri('VM'), Icons.uri('toString'), Icons.kindUri('AWS')], [uri(AWS), uri(VM), '', '']);
  assert.deepEqual([Icons.has('AWS'), Icons.has('toString'), Icons.hasKind('VM'), Icons.hasKind('AWS')], [true, false, true, false]);
  assert.equal(String(Icons.appImg('A "B" <script>')), `<img class="app-logo" src="${uri(svg('#222222'))}" alt="A &quot;B&quot; &lt;script&gt;">`);
});

test('a page without icons, or with a wrong block, works without them', () => {
  for (const block of [undefined, {app: ''}, {app: 5}, 'wrong']) {
    const {Icons} = page(block);
    assert.deepEqual([Icons.has('AWS'), Icons.hasApp(), Icons.appUri(), String(Icons.appImg('x')), String(Icons.both('AWS', 'VM'))], [false, false, '', '', '']);
  }
});

test('in the dark theme the dark grey fills, and only those, take the colour of the text', () => {
  const inks = ['#252f3e', '#000', '#1a1a1a', '#0a0a0a', '#7b7b7b', '#020', '#303030'];
  const colours = ['#7d7d7d', '#0c59a2', '#00a', '#ff9900', '#500', '#ffffff'];
  const {Icons, Theme} = page({providers: {X: svg(...inks, ...colours)}, app: svg('#222222')});
  const light = Icons.uri('X');
  Theme.set('dark', false);
  assert.equal(Icons.uri('X'), uri(svg(...inks.map(() => FG), ...colours)));
  assert.equal(Icons.appUri(), uri(svg(FG)));
  Theme.set('light', false);
  assert.equal(Icons.uri('X'), light);
});

test('the labels of a chart have the image of each provider and kind once, and the text of a category goes after its icons', () => {
  const {Icons} = page(BLOCK);
  const style = (text) => ({width: 16, height: 16, backgroundColor: {image: uri(text)}});
  const {rich, formatter} = Icons.rich(['AWS', 'Azure', 'AWS', 'Nobody'], ['VM', 'BROWSER_SERVICE', 'VM', 'VM']);
  assert.deepEqual(plain(rich), {i_0: style(AWS), i_1: style(BLOCK.providers.Azure), k_0: style(VM)});
  assert.deepEqual(['a', 'b', 'c', 'd', 'e'].map(formatter), ['{i_0|} {k_0|} a', '{i_1|} b', '{i_0|} {k_0|} c', '{k_0|} d', 'e']);
  assert.equal(Icons.rich(['AWS']).formatter('a', 0), '{i_0|} a');
});
