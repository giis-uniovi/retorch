/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* The part of the DOM that the dashboard uses, enough to run the real page under node --test: an HTML parser, the selectors
   tag, #id, .class, [attribute], [attribute="value"], :checked, descendants and lists, form controls, focus and events that bubble. */
const VOID = new Set(['meta', 'link', 'input', 'br', 'hr', 'img']);
const ENTITIES = {amp: '&', lt: '<', gt: '>', quot: '"', '#39': "'"};
const decode = (text) => text.replace(/&(amp|lt|gt|quot|#39);/g, (all, name) => ENTITIES[name]);

class Element {
  constructor(document, tag, attributes) {
    Object.assign(this, {ownerDocument: document, tag, attributes, children: [], parentNode: null, listeners: {}, isChecked: 'checked' in attributes});
    this.style = {setProperty(name, value) { this[name] = value; }};
  }

  get id() { return this.attributes.id || ''; }
  get clientWidth() { return this.ownerDocument.width; }
  /* dataset.fooBar is the attribute data-foo-bar. */
  get dataset() {
    const attribute = (name) => 'data-' + name.replace(/[A-Z]/g, (c) => '-' + c.toLowerCase());
    return new Proxy(this, {
      get: (element, name) => element.getAttribute(attribute(name)) ?? undefined,
      set: (element, name, value) => { element.setAttribute(attribute(name), value); return true; }
    });
  }
  getAttribute(name) { return name in this.attributes ? this.attributes[name] : null; }
  setAttribute(name, value) { this.attributes[name] = String(value); }
  removeAttribute(name) { delete this.attributes[name]; }
  hasAttribute(name) { return name in this.attributes; }
  get hidden() { return this.hasAttribute('hidden'); }
  set hidden(value) { if (value) { this.setAttribute('hidden', ''); } else { this.removeAttribute('hidden'); } }

  get checked() { return this.isChecked; }
  set checked(value) {
    this.isChecked = value;
    if (value && this.getAttribute('type') === 'radio') {
      this.ownerDocument.querySelectorAll(`input[name="${this.getAttribute('name')}"]`).forEach((other) => { if (other !== this) { other.isChecked = false; } });
    }
  }

  /* A select has the value of its selected option, '' when the last value set is not one of the options (as in a browser). */
  get value() {
    if (this.tag !== 'select') { return this.text === undefined ? this.getAttribute('value') || '' : this.text; }
    const values = this.querySelectorAll('option').map((o) => o.getAttribute('value'));
    return this.text === undefined ? values[0] || '' : values.includes(this.text) ? this.text : '';
  }
  set value(value) { this.text = String(value); }

  get textContent() { return this.children.map((c) => (typeof c === 'string' ? c : c.textContent)).join(''); }
  set textContent(text) { this.children = text === '' ? [] : [String(text)]; }
  set innerHTML(html) { this.children = []; parse(this, html); }

  contains(node) { return node === this || (!!node.parentNode && this.contains(node.parentNode)); }
  closest(selector) { return matcher(selector)(this) ? this : this.parentNode ? this.parentNode.closest(selector) : null; }
  querySelectorAll(selector) {
    const passes = matcher(selector);
    const found = [];
    const visit = (element) => element.children.forEach((c) => { if (typeof c !== 'string') { if (passes(c)) { found.push(c); } visit(c); } });
    visit(this);
    return found;
  }
  querySelector(selector) { return this.querySelectorAll(selector)[0] || null; }

  /* document.scrolled: whether the last focus could move the page. */
  focus(options) { this.ownerDocument.focused = this; this.ownerDocument.scrolled = !(options && options.preventScroll); }
  addEventListener(type, listener) { (this.listeners[type] ||= []).push(listener); }
}

/* The test of an element for each selector, compiled once: selector -> (element) => boolean. */
const compiled = new Map();

function matcher(selector) {
  if (!compiled.has(selector)) {
    const options = selector.split(',').map((one) => {
      const parts = one.trim().split(/\s+(?![^[]*\])/);
      const last = compilePart(parts.pop());
      const ancestors = parts.length ? parts.join(' ') : null;
      return (element) => last(element) && (!ancestors || (!!element.parentNode && !!element.parentNode.closest(ancestors)));
    });
    compiled.set(selector, (element) => options.some((option) => option(element)));
  }
  return compiled.get(selector);
}

function compilePart(part) {
  const tokens = part.match(/^[a-z]\w*|#[\w-]+|\.[\w-]+|:checked|\[[\w-]+(?:="(?:\\.|[^"])*")?\]/g);
  if (!tokens || tokens.join('') !== part) { throw new Error('selector not supported by helpers/dom.mjs: ' + part); }
  const tests = tokens.map((token) => {
    const name = token.slice(1);
    if (token[0] === '#') { return (e) => e.attributes.id === name; }
    if (token[0] === '.') { return (e) => (e.attributes.class || '').split(' ').includes(name); }
    if (token[0] === ':') { return (e) => e.checked; }
    if (token[0] !== '[') { return (e) => e.tag === token; }
    const [, attribute, text] = /^\[([\w-]+)(?:="(.*)")?\]$/.exec(token);
    const value = text === undefined ? undefined : text.replace(/\\(.)/g, '$1');
    return (e) => e.hasAttribute(attribute) && (value === undefined || e.getAttribute(attribute) === value);
  });
  return (element) => tests.every((passes) => passes(element));
}

function parse(root, html) {
  let open = root;
  for (const [token, closed, tag, attributes, empty] of html.matchAll(/<!--[^]*?-->|<!DOCTYPE[^>]*>|<\/([\w-]+)>|<([\w-]+)((?:\s+[\w:-]+(?:="[^"]*")?)*)\s*(\/?)>|[^<]+/g)) {
    if (closed) {
      if (open.tag !== closed.toLowerCase()) { throw new Error(`</${closed}> closes <${open.tag}>`); }
      open = open.parentNode;
    } else if (tag) {
      const pairs = [...attributes.matchAll(/([\w:-]+)(?:="([^"]*)")?/g)].map((m) => [m[1], decode(m[2] || '')]);
      const element = new Element(root.ownerDocument, tag.toLowerCase(), Object.fromEntries(pairs));
      element.parentNode = open;
      open.children.push(element);
      if (!empty && !VOID.has(element.tag)) { open = element; }
    } else if (token[0] !== '<') {
      open.children.push(decode(token));
    }
  }
  if (open !== root) { throw new Error(`<${open.tag}> is not closed`); }
}

/* A canvas that keeps what is drawn on it, one text per call (with the colour of what is painted). */
function createCanvas() {
  const drawing = [];
  const context = {};
  for (const name of ['scale', 'beginPath', 'moveTo', 'lineTo', 'arc']) { context[name] = (...args) => drawing.push([name, ...args].join(' ')); }
  for (const name of ['fill', 'fillRect']) { context[name] = (...args) => drawing.push([name, ...args, context.fillStyle].join(' ')); }
  context.stroke = () => drawing.push(`stroke ${context.lineWidth}px ${context.strokeStyle}`);
  return {drawing, getContext: (type) => (type === '2d' ? context : null)};
}

/* A document with this HTML. width: the width in pixels of every element. */
export function createDocument(html, width) {
  const document = {
    width, title: '', focused: null, listeners: {},
    get documentElement() { return this.root.querySelector('html'); },
    get body() { return this.root.querySelector('body'); },
    get activeElement() { return this.focused && this.root.contains(this.focused) && inTree(this.focused) ? this.focused : this.body; },
    getElementById(id) { return this.root.querySelector(`[id="${id}"]`); },
    querySelector(selector) { return this.root.querySelector(selector); },
    querySelectorAll(selector) { return this.root.querySelectorAll(selector); },
    addEventListener: Element.prototype.addEventListener,
    createElement: (tag) => (tag === 'canvas' ? createCanvas() : null)
  };
  document.root = new Element(document, '#document', {});
  document.root.innerHTML = html;
  return document;
}

/* An element removed by a render still has its parent: it is in the page only when every parent has it as a child. */
const inTree = (element) => !element.parentNode || (element.parentNode.children.includes(element) && inTree(element.parentNode));

/* Sends an event to an element: the listeners of its ancestors and of the document run too. */
export function dispatch(target, type, properties) {
  const event = {type, target, prevented: false, preventDefault() { this.prevented = true; }, ...properties};
  for (let at = target; at; at = at.parentNode) { (at.listeners[type] || []).forEach((listener) => listener(event)); }
  (target.ownerDocument.listeners[type] || []).forEach((listener) => listener(event));
  return event;
}

const BLOCKS = new Set(['div', 'p', 'h1', 'h2', 'h3', 'h4', 'ul', 'li', 'dl', 'table', 'caption', 'tr', 'details', 'summary', 'section', 'fieldset', 'legend']);
const squash = (text) => text.replace(/\s+/g, ' ').trim();

/* What a user (of the screen or of a screen reader) finds inside an element, one line of text per block:
     [x] ticked, [ ] not ticked, [text] button, [text*] the current or pressed button, {a|b*} select with b selected,
     <img alt or, when decorative, its svg text>, link -> address, "name: value" of a definition list, cells joined by |,
     "== name ==" region or group with an accessible name, !text! emphasised row, (background) colour mark. */
export function outline(element) {
  return write(element).split('\n').map(squash).filter((line) => line !== '');
}

function write(node) {
  if (typeof node === 'string') { return node.replace(/\s+/g, ' '); }
  if (node.hidden) { return ''; }
  const inside = () => node.children.map(write).join('');
  const label = node.getAttribute('aria-label') || '';
  const current = node.getAttribute('aria-current') === 'true' || node.getAttribute('aria-pressed') === 'true' ? '*' : '';
  switch (node.tag) {
    case 'svg': return '';
    case 'img': return `<${node.getAttribute('alt') || decodeURIComponent(node.getAttribute('src')).replace(/^.*?,|<[^>]*>/g, '')}>`;
    case 'input': return ['radio', 'checkbox'].includes(node.getAttribute('type')) ? `[${node.checked ? 'x' : ' '}]${label}` : `(${node.value})`;
    case 'select': return `{${node.querySelectorAll('option').map((o) => o.textContent + (o.getAttribute('value') === node.value ? '*' : '')).join('|')}}`;
    case 'button': return `[${label || squash(inside())}${current}]`;
    case 'a': return `${squash(inside())} -> ${node.getAttribute('href')}`;
    case 'dt': return '\n' + inside();
    case 'dd': return `: ${inside()}\n`;
    case 'tr': {
      const cells = node.children.filter((c) => typeof c !== 'string').map((c) => squash(write(c))).join(' | ');
      return `\n${/\b(sel|best)\b/.test(node.getAttribute('class')) ? `!${cells}!` : cells}\n`;
    }
    default: {
      const labelledBy = node.getAttribute('aria-labelledby');
      const name = labelledBy ? labelledBy.split(' ').map((id) => squash(node.ownerDocument.getElementById(id).textContent)).join(' ') : node.getAttribute('role') ? label : '';
      const mark = /^background:(.*)$/.exec(node.getAttribute('style') || '');
      const text = (name ? `\n== ${name} ==\n` : '') + (mark ? `(${mark[1]})` : '') + inside();
      return BLOCKS.has(node.tag) ? `\n${text}\n` : text;
    }
  }
}
