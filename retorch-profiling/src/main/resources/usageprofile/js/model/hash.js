/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Model: the deep links. The only place that knows the format of the URL hash, in both directions:
   parse(hash, ctx) -> patch of the state (only the keys the link has, validated) and serialize(state, ctx) -> hash text, so that
   parse(serialize(s)) gives s back for every valid state. A key is written only when it differs from the default state (the
   language of the browser, theme auto, the cheapest alternative selected and compared, ...). Keys of the link:
     lang=es|en|fr|de  theme=auto|light|dark  alt=<alternative id>  node=<TJob id>  over=0|1  metric=usd|pct
     sort=cost|provider|over  cmpgroup=phase|tjob  cmp=all|none|cheapest | cmpids=<id>,<id>... (',' and '%' escaped as %2C and %25 inside an id)
     group=phase|object  cont=storage|mem|cpu  noprov=<provider>,... (hidden providers)  kind=<VM|CONTAINER|BROWSER_SERVICE>  region=<region>
     runs=  days=  pattern=perRun|always|hours  hours=  disc=  buy=<termYears>-<payment>|od */
const Hash = (() => {
  const SIM_KEYS = ['runs', 'days', 'pattern', 'hours', 'disc', 'buy'];
  const SIMPLE = [['lang', 'lang'], ['theme', 'theme'], ['alt', 'selectedAlt'], ['node', 'node'], ['metric', 'metric'], ['sort', 'sort'], ['cmpgroup', 'cmpGroup'], ['group', 'group'],
    ['cont', 'contMetric']];

  /* Lists are comma separated: only '%' and ',' are escaped inside an id (the URL encoding of the whole hash does the rest). */
  const split = (text) => text ? text.split(',').map(decodeURIComponent) : [];
  const join = (ids) => ids.map((id) => id.replaceAll('%', '%25').replaceAll(',', '%2C')).join(',');
  const same = (a, b) => JSON.stringify(a) === JSON.stringify(b);

  const params = (hash) => new URLSearchParams(String(hash || '').replace(/^#/, ''));

  /* The ids of a list of the link, or undefined when it is missing or badly encoded. */
  const readList = (text) => {
    if (text === undefined) { return undefined; }
    try { return split(text); } catch { return undefined; }
  };

  /* An object with the entries that have a value. */
  const given = (entries) => Object.fromEntries(entries.filter(([, value]) => value !== undefined));

  /* How the compared alternatives are written in a link. */
  const comparedParam = (compared, ctx) => {
    if (same(compared, ctx.altIds)) { return ['cmp', 'all']; }
    return compared.length ? ['cmpids', join(compared)] : ['cmp', 'none'];
  };

  /* Reads the keys of the link into a patch of the state (unknown or invalid values are dropped). */
  const parse = (hash, ctx) => {
    const p = params(hash);
    const patch = {};
    const get = (key) => p.has(key) ? p.get(key) : undefined;
    for (const pair of SIMPLE) { if (get(pair[0]) !== undefined) { patch[pair[1]] = get(pair[0]); } }
    if (get('over') === '0' || get('over') === '1') { patch.showOver = get('over') === '1'; }
    const named = new Map([['all', ctx.altIds], ['none', []], ['cheapest', ctx.cheapestIds]]);
    const compared = readList(get('cmpids')) ?? named.get(get('cmp'));
    if (compared !== undefined) { patch.compared = compared; }
    const filters = given([['offProviders', readList(get('noprov'))], ['kind', get('kind')], ['region', get('region')]]);
    if (Object.keys(filters).length) { patch.filters = filters; }
    const sim = given(SIM_KEYS.map((key) => [key, get(key)]));
    if (Object.keys(sim).length) { patch.sim = sim; }
    return State.sanitize(patch, ctx);
  };

  /* The hash text (no leading #) of a state: only what differs from the default state. */
  const serialize = (state, ctx) => {
    const d = State.defaults(ctx);
    const out = new URLSearchParams();
    for (const pair of SIMPLE) {
      const value = state[pair[1]];
      if (value !== null && value !== d[pair[1]]) { out.set(pair[0], value); }
    }
    if (state.showOver !== d.showOver) { out.set('over', state.showOver ? '1' : '0'); }
    if (!same(state.compared, d.compared)) { out.set(...comparedParam(state.compared, ctx)); }
    if (state.filters.offProviders.length) { out.set('noprov', join(state.filters.offProviders)); }
    if (state.filters.kind) { out.set('kind', state.filters.kind); }
    if (state.filters.region) { out.set('region', state.filters.region); }
    for (const key of SIM_KEYS) { if (state.sim[key] !== d.sim[key]) { out.set(key, String(state.sim[key])); } }
    return out.toString();
  };

  return {parse, serialize};
})();
