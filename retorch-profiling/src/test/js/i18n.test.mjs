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

const placeholders = (s) => (String(s).match(/\{[A-Za-z]+\}/g) || []).sort().join(',');

test('the languages are the ones of the page and all have the keys of English, with a text and the same placeholders', () => {
  const {I18n} = load(['i18n.js'], ['I18n']);
  assert.deepEqual([...I18n.LANGS], LANGS);
  assert.deepEqual([...LANGS].sort(), fs.readdirSync(path.join(RESOURCES, 'i18n')).map((f) => f.replace('.json', '')).sort());
  for (const lang of LANGS) {
    assert.deepEqual(Object.keys(texts[lang]).sort(), Object.keys(texts.en).sort(), lang);
    for (const [key, text] of Object.entries(texts[lang])) {
      assert.notEqual(String(text).trim(), '', lang + ' has an empty text for ' + key);
      assert.equal(placeholders(text), placeholders(texts.en[key]), lang + ' changes the placeholders of ' + key);
    }
  }
});

test('every key the scripts and the page use literally exists in English', () => {
  const sources = [path.join(RESOURCES, 'usageprofile.html'), ...fs.readdirSync(JS_DIR, {recursive: true}).filter((f) => f.endsWith('.js')).map((f) => path.join(JS_DIR, f))];
  const used = new Set();
  for (const file of sources) {
    const code = fs.readFileSync(file, 'utf8');
    // a literal key ends with a name; 'sim.pay.' + x is a prefix of a computed key and is skipped
    for (const m of code.matchAll(/\b(?:I18n\.)?t\(\s*'([a-z][A-Za-z0-9.-]*\.[A-Za-z0-9.-]*[A-Za-z0-9-])'/g)) { used.add(m[1]); }
    for (const m of code.matchAll(/data-i18n(?:-label|-tip)?="([^"]+)"/g)) { used.add(m[1]); }
  }
  assert.ok(used.size > 50);
  assert.deepEqual([...used].filter((k) => !(k in texts.en)), []);
});

test('a text is taken from the current language, then from English, and then it is the key', () => {
  const {I18n} = load(['i18n.js'], ['I18n']);
  assert.equal(I18n.t('a', {x: 1}), 'a');
  I18n.load({en: {a: 'A {x}', b: 'B'}, es: {a: 'AA {x}{x}'}});
  I18n.set('es', false);
  assert.deepEqual([I18n.t('a', {x: 1}), I18n.t('b'), I18n.t('missing.key')], ['AA 11', 'B', 'missing.key']);
  I18n.set('xx', false);
  assert.equal(I18n.lang(), 'en');
  const detected = (language) => load(['i18n.js'], ['I18n'], {globals: {navigator: {language}}}).I18n.detect();
  assert.deepEqual(['ES-mx', 'fr', 'it-IT', undefined].map(detected), ['es', 'fr', 'en', 'en']);
});
