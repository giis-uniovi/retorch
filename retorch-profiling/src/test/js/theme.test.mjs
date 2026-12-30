/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import {JS_DIR, load} from './helpers/load.mjs';

const CSS = fs.readFileSync(path.resolve(JS_DIR, '..', 'usageprofile.css'), 'utf8').split('\r\n').join('\n');

/* The custom properties declared inside the block that starts with this selector (the theme tokens). */
function tokens(selector) {
  const start = CSS.indexOf('  ' + selector + ' {');
  assert.ok(start >= 0, selector);
  const body = CSS.slice(start, CSS.indexOf('\n  }', start));
  const found = {};
  for (const m of body.matchAll(/^\s*(--[A-Za-z0-9-]+):\s*([^;]+);/gm)) { found[m[1]] = m[2].trim(); }
  return found;
}

const light = tokens(':root');
const dark = Object.assign({}, light, tokens('html[data-theme="dark"]'));

const luminance = (hex) => {
  const h = hex.length === 4 ? '#' + [...hex.slice(1)].map((c) => c + c).join('') : hex;
  const [r, g, b] = [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16) / 255).map((v) => (v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4));
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
};
const contrast = (a, b) => { const [x, y] = [luminance(a), luminance(b)]; return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05); };

test('the colours of the charts are the custom properties of the CSS, read again when the theme changes', () => {
  const vars = Object.fromEntries(Object.entries(light).map(([name, value]) => [name, ' ' + value]));
  const {Theme} = load(['theme.js'], ['Theme'], {vars});
  const {cycle, phase, object, series, ...texts} = Theme.colors();
  const read = {...Object.fromEntries(Object.entries(texts).map(([name, value]) => ['--' + name, value])), ...Object.fromEntries(cycle.map((value, i) => ['--cycle-' + i, value]))};
  for (const [palette, colours] of Object.entries({phase, object, series})) { for (const key of Object.keys(colours)) { read[`--${palette}-${key}`] = colours[key]; } }
  const used = Object.keys(light).filter((name) => /^--((phase|object|series|cycle)-.*|fg|muted|line|card|accent)$/.test(name));
  assert.deepEqual(read, Object.fromEntries(used.map((name) => [name, light[name]])));
  assert.deepEqual([Theme.cycleColor(1), Theme.cycleColor(12)], [light['--cycle-1'], light['--cycle-2']]);
  vars['--fg'] = '#000000';
  assert.equal(Theme.colors().fg, light['--fg'], 'the colours are cached');
  Theme.set('dark', false);
  assert.equal(Theme.colors().fg, '#000000');
  Theme.set('blue', false);
  assert.equal(Theme.mode(), 'auto');
});

test('every palette colour keeps 3:1 against the card in both themes (WCAG 1.4.11)', () => {
  const names = Object.keys(light).filter((k) => /^--(phase|object|series|cycle)-/.test(k));
  assert.ok(names.length >= 24);
  for (const [theme, values] of [['light', light], ['dark', dark]]) {
    for (const name of names) {
      assert.ok(contrast(values[name], values['--card']) >= 3, `${name} in ${theme}: ${contrast(values[name], values['--card']).toFixed(2)}`);
    }
  }
});

test('the CSS keeps the tokens one per line and has no !important', () => {
  const tokenLines = CSS.split('\n').filter((l) => /^\s+--[A-Za-z0-9-]+:/.test(l));
  assert.ok(tokenLines.length > 40);
  for (const line of tokenLines) { assert.equal((line.match(/--[A-Za-z0-9-]+:/g) || []).length, 1, line); }
  assert.ok(!CSS.includes('!important'), 'the layers make !important unnecessary');
  for (const section of ['tokens', 'base', 'layout', 'components', 'charts', 'responsive', 'utilities', 'forced']) {
    assert.ok(CSS.includes('@layer ' + section + ' {'), section);
  }
});
