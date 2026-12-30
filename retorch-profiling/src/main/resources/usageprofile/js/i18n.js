/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Translations (es, en, fr, de). The texts are not in this file: one JSON per language (resources/usageprofile/i18n/<lang>.json) that
   the generator inlines in <script type="application/json" id="i18n">. Keys are shared by every language (tests check it); a missing
   key falls back to English, and then to the key itself. */
const I18n = (() => {
  const LANGS = ['es', 'en', 'fr', 'de'];
  const STORE_KEY = 'retorch.lang';

  let TEXT = {}; // {lang: {key: text}}, read from the page (see load)
  let current = 'en';

  const detect = () => {
    const code = String(navigator.language || 'en').slice(0, 2).toLowerCase();
    return LANGS.includes(code) ? code : 'en';
  };

  const stored = () => {
    try { return window.localStorage.getItem(STORE_KEY); } catch { return null; }
  };

  /* texts: {lang: {key: text}}; the page loads them at start, tests load the JSON files. */
  const load = (texts) => { TEXT = texts ?? {}; };

  const loadFromPage = () => {
    const node = document.getElementById('i18n');
    if (!node) { return; }
    try { load(JSON.parse(node.textContent)); } catch { /* the texts are missing: the keys are shown */ }
  };

  const t = (key, params) => {
    const table = TEXT[current] ?? TEXT.en ?? {};
    const english = TEXT.en ?? {};
    let text = table[key] ?? english[key] ?? key;
    for (const name of Object.keys(params ?? {})) { text = text.replaceAll(`{${name}}`, () => String(params[name])); }
    return text;
  };

  /* Updates every element declared with data-i18n / -label / -tip and the document language and title. */
  const apply = () => {
    document.documentElement.lang = current;
    document.title = t('app.title');
    for (const e of document.querySelectorAll('[data-i18n]')) { e.textContent = t(e.dataset.i18n); }
    for (const e of document.querySelectorAll('[data-i18n-label]')) { e.setAttribute('aria-label', t(e.dataset.i18nLabel)); }
    for (const e of document.querySelectorAll('[data-i18n-tip]')) { e.setAttribute('title', t(e.dataset.i18nTip)); }
  };

  const set = (lang, remember) => {
    current = LANGS.includes(lang) ? lang : 'en';
    if (remember) { try { window.localStorage.setItem(STORE_KEY, current); } catch { /* storage unavailable */ } }
  };

  const init = () => {
    loadFromPage();
    set(stored() || detect(), false);
  };

  return {LANGS, t, lang: () => current, set, init, apply, detect, load};
})();
