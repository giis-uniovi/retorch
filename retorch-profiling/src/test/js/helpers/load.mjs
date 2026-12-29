/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Loads the dashboard scripts (IIFE namespaces declared with const, as in the page: one global scope) into a vm context with
   minimal browser stubs, so the pure logic can be tested with node --test. */
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import {fileURLToPath, pathToFileURL} from 'node:url';

export const JS_DIR = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../../main/resources/usageprofile/js');

/* A plain copy of a value built inside the vm context (it has other prototypes), so it can be compared by value. */
export const plain = (value) => JSON.parse(JSON.stringify(value));

/* files: script names relative to js/ (e.g. 'format.js'); names: the namespaces to return (e.g. ['Fmt']). */
export function load(files, names, options) {
  const opts = options || {};
  const store = {};
  const documentStub = {
    documentElement: {dataset: {}, setAttribute() {}, getAttribute() { return null; }, lang: 'en', style: {}},
    // options.elements: {id: element stub} (e.g. the #icons data block)
    getElementById(id) { return (opts.elements && opts.elements[id]) || null; },
    querySelectorAll() { return []; },
    title: ''
  };
  const sandbox = {
    window: {matchMedia: null, innerWidth: 1300, devicePixelRatio: 1, localStorage: {getItem: (k) => (k in store ? store[k] : null), setItem: (k, v) => { store[k] = String(v); }},
      addEventListener() {}, location: {hash: ''}, history: {replaceState() {}}},
    document: documentStub,
    navigator: {language: 'en'},
    // options.vars: the CSS custom properties the page would have {'--fg': '#000', ...}
    getComputedStyle: () => ({fontSize: '16px', getPropertyValue: (name) => (opts.vars && opts.vars[name]) || ''}),
    console, URL, URLSearchParams, encodeURIComponent, decodeURIComponent
  };
  sandbox.window.document = documentStub;
  // options.globals: the stubs a test needs, over the ones above
  Object.assign(sandbox, opts.globals);
  const context = vm.createContext(sandbox);
  // one script per file, named by its URL, so that the coverage of node --test maps what runs to the source files
  for (const file of files.map((f) => path.join(JS_DIR, f))) {
    vm.runInContext(fs.readFileSync(file, 'utf8'), context, {filename: pathToFileURL(file).href});
  }
  return vm.runInContext('({' + names.join(',') + '})', context);
}
