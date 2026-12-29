/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import {JS_DIR, load} from './helpers/load.mjs';
import {LANGS, RESOURCES, texts} from './helpers/texts.mjs';

/* The names the Java side writes in the page data (meta), taken from a benchmark of the generated JSON. */
const {meta} = JSON.parse(fs.readFileSync(path.resolve(JS_DIR, '../../../../test/resources/usageprofile/bmk/page-containers.json'), 'utf8'));
const CSS = fs.readFileSync(path.join(RESOURCES, 'usageprofile.css'), 'utf8');
const vars = Object.fromEntries([...CSS.matchAll(/^\s*(--(?:phase|object)-[A-Za-z0-9-]+):\s*([^;]+);/gm)].map((m) => [m[1], m[2].trim()]));
const {Theme, ChartPatterns} = load(['theme.js', 'charts/patterns.js'], ['Theme', 'ChartPatterns'], {vars});

test('every phase, kind and object of the page data has its text, colour and pattern', () => {
  const colors = Theme.colors();
  for (const lang of LANGS) {
    for (const [prefix, names] of [['phase', meta.phases], ['kind', meta.kinds], ['obj', meta.objects]]) {
      for (const name of names) { assert.ok(texts[lang][`${prefix}.${name}`], `${lang} ${prefix}.${name}`); }
    }
  }
  for (const phase of meta.phases) {
    assert.ok(ChartPatterns.PHASE_PATTERNS[phase], 'pattern of ' + phase);
    assert.ok(colors.phase[phase], 'colour of ' + phase);
  }
  for (const object of meta.objects) { assert.ok(colors.object[object], 'colour of ' + object); }
});
