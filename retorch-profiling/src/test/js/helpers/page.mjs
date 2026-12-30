/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Opens the real page (usageprofile.html and every script of scripts.txt, app.js included) on the small DOM of dom.mjs, with fake
   ECharts and timers, so that the tests act as a user and look at what the page shows. The texts are the translation keys with
   their parameters ('graph.stage n=1'; 'es:graph.stage n=1' in the other languages) and the colours the names of the CSS custom
   properties ('--fg'; 'dark --fg' in the dark theme): the tests do not depend on the wording or on the palette. */
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {createDocument, dispatch, outline} from './dom.mjs';
import {JS_DIR, load, plain} from './load.mjs';
import {report} from './report.mjs';
import {LANGS, RESOURCES, texts} from './texts.mjs';

const HTML = fs.readFileSync(path.join(RESOURCES, 'usageprofile.html'), 'utf8');
const SCRIPTS = fs.readFileSync(path.join(JS_DIR, 'scripts.txt'), 'utf8').split(/\r?\n/).filter((line) => line && !line.startsWith('#'));
const EXPECTED = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../expected');

const keyTexts = (lang) => Object.fromEntries(Object.entries(texts.en).map(([key, text]) => [key, (lang === 'en' ? '' : lang + ':') + key +
  [...new Set(String(text).match(/\{\w+\}/g) || [])].sort().map((p) => ` ${p.slice(1, -1)}=${p}`).join('')]));
const I18N = JSON.stringify(Object.fromEntries(LANGS.map((lang) => [lang, keyTexts(lang)])));
const icon = (name) => `<svg>${name}<path fill="#000000"/></svg>`;
const ICONS = {providers: {Azure: icon('Azure'), AWS: icon('AWS')}, kinds: {VM: icon('vm'), CONTAINER: icon('container')}};

/* setTimeout and the like with a clock that only advances with tick(ms). */
function fakeTimers() {
  let now = 0;
  let next = 1;
  const pending = new Map();
  const add = (action, delay) => { pending.set(next, {action, at: now + delay}); return next++; };
  return {
    setTimeout: add, clearTimeout: (id) => pending.delete(id), requestAnimationFrame: (action) => add(action, 16),
    tick(ms) {
      const end = now + ms;
      for (;;) {
        const due = [...pending].filter(([, t]) => t.at <= end).sort((a, b) => a[1].at - b[1].at)[0];
        if (!due) { break; }
        pending.delete(due[0]);
        now = due[1].at;
        due[1].action();
      }
      now = end;
    }
  };
}

/* ECharts that keeps what the page gives it: charts.get(id) is the chart alive in the element with that id, drawn the ids of the charts
   in the order they were created. As the real one, a zoom that the page asks for sends the event of a zoom of the user. */
function fakeECharts() {
  const charts = new Map();
  const drawn = [];
  const register = (handlers) => (type, handler) => { (handlers[type] ||= []).push(handler); };
  return {charts, drawn, init(node) {
    assert.ok(!charts.has(node.id), 'the previous chart of ' + node.id + ' was not disposed');
    const handlers = {};
    const background = {};
    const chart = {
      node, actions: [], resizes: 0, setOption(option) { this.option = option; }, resize() { this.resizes++; },
      dispatchAction(action) { this.actions.push(plain(action)); if (action.type === 'dataZoom') { this.fire('datazoom', action); } },
      dispose() { assert.equal(this.actions.at(-1)?.type, 'hideTip', 'a tooltip pending on a disposed chart throws'); charts.delete(node.id); }, on: register(handlers), getZr: () => ({on: register(background)}),
      fire: (type, event) => handlers[type].forEach((handler) => handler(event)), fireBackground: (type, event) => background[type].forEach((handler) => handler(event))
    };
    charts.set(node.id, chart);
    drawn.push(node.id);
    return chart;
  }};
}

/* options: report (changes over helpers/report.mjs), hash, stored (localStorage), dark (preference of the
   system), mediaListener (null without matchMedia), app (svg of the logo of the application), width and rootFont in pixels. */
export function openPage(options = {}) {
  const o = {report: {}, hash: '', stored: {}, dark: false, mediaListener: 'change', width: 1280, rootFont: 16, ...options};
  const document = createDocument(HTML, o.width);
  const block = (id, text) => { document.getElementById(id).textContent = text; };
  block('i18n', I18N);
  block('icons', JSON.stringify({...ICONS, app: o.app}));
  block('data', JSON.stringify({...report, ...o.report}));
  const timers = fakeTimers();
  const echarts = fakeECharts();
  const media = {matches: o.dark, addEventListener(type, listener) { this[type] = listener; }};
  const contrast = {addEventListener(type, listener) { this[type] = listener; }};
  const queries = {'(prefers-color-scheme: dark)': media, '(prefers-contrast: more)': contrast};
  const listeners = {};
  const window = {
    ...timers, document, innerWidth: 700, devicePixelRatio: 1, location: {hash: o.hash, pathname: '/profile.html', search: '?v=1'},
    localStorage: {getItem: (key) => o.stored[key] ?? null, setItem: (key, value) => { o.stored[key] = value; }},
    history: {replaceState(state, title, url) { window.url = url; window.location.hash = url.startsWith('#') ? url : ''; }},
    matchMedia: o.mediaListener ? (query) => queries[query] : undefined,
    addEventListener(type, listener) { listeners[type] = listener; }
  };
  const colour = (name) => ` ${document.documentElement.getAttribute('data-theme') === 'dark' ? 'dark ' : ''}${name}`; // the value of a property starts with a space
  load(SCRIPTS, [], {globals: {window, document, echarts, navigator: {language: 'en-GB'},
    getComputedStyle: () => ({fontSize: o.rootFont + 'px', getPropertyValue: colour})}});

  const find = (selector) => {
    const found = document.querySelector(selector);
    assert.ok(found, selector + ' is not in the page');
    return found;
  };
  return {
    document, window, stored: o.stored, find, tick: timers.tick,
    chart: (id) => echarts.charts.get(id),
    /* The charts drawn since the last call. */
    redrawn: () => echarts.drawn.splice(0),
    outline: (selector) => outline(find(selector)),
    text: (selector) => find(selector).textContent,
    announced() { timers.tick(16); return find('#live').textContent; },
    /* A click, with what the browser does before the listeners run: focus, and the change of a checkbox or radio. */
    click(selector) {
      const target = find(selector);
      const type = target.getAttribute('type');
      if (['button', 'input'].includes(target.tag)) { target.focus(); }
      if (type === 'checkbox' || type === 'radio') { target.checked = type === 'radio' || !target.checked; }
      dispatch(target, 'click');
      if (type === 'checkbox' || type === 'radio') { dispatch(target, 'change'); }
    },
    choose(selector, value) { find(selector).value = value; dispatch(find(selector), 'change'); },
    type(selector, value) { find(selector).value = value; dispatch(find(selector), 'input'); },
    leave: (selector) => dispatch(find(selector), 'change'), // the browser commits what was typed
    submit: (selector) => dispatch(find(selector), 'submit'),
    press: (key) => dispatch(document.activeElement, 'keydown', {key}),
    follow(hash) { window.location.hash = hash; listeners.hashchange(); },
    resize(width, rootFont) { document.width = width; o.rootFont = rootFont; listeners.resize(); },
    systemTheme(dark) { media.matches = dark; media.change(); },
    systemContrast() { contrast.change(); },
    /* Everything the page shows: its texts and controls, its images and its charts. */
    everything: () => ({texts: ['#top', '#content'].flatMap((id) => outline(find(id))), images: document.querySelectorAll('img').map((i) => i.getAttribute('src')),
      charts: [...echarts.charts.keys()].sort().map((id) => plain(echarts.charts.get(id).option))})
  };
}

/* The option of a chart as data; its functions are dropped (the tests call them). */
export const drawn = (page, id) => ({label: page.chart(id).node.getAttribute('aria-label'), height: page.chart(id).node.style.height, option: plain(page.chart(id).option)});

/* JSON with as many short values per line as fit in 150 characters, so that an expected file reads like the option of a chart. */
function format(value, indent = '') {
  const line = JSON.stringify(value);
  if (line.length + indent.length <= 150 || typeof value !== 'object') { return line; }
  const inner = indent + ' ';
  const parts = Array.isArray(value) ? value.map((v) => format(v, inner)) : Object.keys(value).map((k) => `${JSON.stringify(k)}: ${format(value[k], inner)}`);
  const lines = [];
  for (const part of parts) {
    const last = lines[lines.length - 1];
    const joined = `${last}, ${part}`;
    if (last && typeof value[0] !== 'string' && !joined.includes('\n') && joined.length + inner.length < 150) { lines[lines.length - 1] = joined; } else { lines.push(part); }
  }
  const [open, close] = Array.isArray(value) ? '[]' : '{}';
  return `${open}\n${lines.map((l) => inner + l).join(',\n')}\n${indent}${close}`;
}

/* Compares what a view shows with expected/<name>.json. UPDATE_EXPECTED=1 npm test writes the files again: review the difference. */
export function assertExpected(name, actual) {
  const file = path.join(EXPECTED, name + '.json');
  if (process.env.UPDATE_EXPECTED) { fs.writeFileSync(file, format(plain(actual)) + '\n'); }
  assert.deepEqual(plain(actual), JSON.parse(fs.readFileSync(file, 'utf8')));
}
