/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* HTML built from templates: Html.t`<p>${value}</p>` escapes every interpolated value (text, translations and data alike), so
   a fragment is never concatenated by hand. Html.raw(text) marks a trusted fragment (already built with Html.t or static markup),
   arrays are joined, and null, undefined and false give nothing. */
const Html = (() => {
  /* A fragment that is already HTML: it is inserted as it is. */
  class Safe {
    constructor(text) { this.text = text; }
    toString() { return this.text; }
  }

  const ENTITIES = {'&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'};

  const esc = (value) => String(value).replace(/[&<>"']/g, (c) => ENTITIES[c]);

  const raw = (text) => new Safe(String(text));

  /* One interpolated value as HTML text. */
  const part = (value) => {
    if (value instanceof Safe) { return value.text; }
    if (Array.isArray(value)) { return value.map(part).join(''); }
    return value === null || value === undefined || value === false ? '' : esc(value);
  };

  /* Tagged template: the static parts are trusted markup, the interpolated values are escaped. */
  const t = (strings, ...values) => new Safe(values.reduce((out, value, i) => out + part(value) + strings[i + 1], strings[0]));

  /* Fragments of a list joined with a separator (itself trusted markup, e.g. ' '). */
  const join = (list, separator) => new Safe(list.map(part).join(separator ?? ''));

  /* Writes a fragment inside an element. */
  const set = (element, fragment) => {
    element.innerHTML = part(fragment);
    return element;
  };

  return {t, raw, esc, join, set, str: part};
})();
