/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Model: the only mutable state of the page, one owner for what the user chose (language, theme, selected alternative and TJob,
   comparison, filters, chart options, simulator inputs). Values are plain data (strings, numbers, booleans, arrays): they are
   compared and serialised as JSON, so any state can be written to the URL and read back (model/hash.js).
   State.create(ctx) -> {get, update}; update(patch) validates every value (invalid ones are ignored) and
   returns the changed keys. ctx (what is valid in this page): {langs, themes, altIds, nodeIds, providers, kinds, regions,
   cheapestIds, buyKeys, lang, defaultLang}. */
const State = (() => {
  const ENUMS = {
    metric: ['usd', 'pct'], sort: ['cost', 'provider', 'over'], cmpGroup: ['phase', 'tjob'], group: ['phase', 'object'],
    contMetric: ['storage', 'mem', 'cpu']
  };
  const SIM_NUMBERS = ['runs', 'days', 'hours', 'disc'];

  const list = (v) => Array.isArray(v) ? v : [];
  const has = (values, v) => list(values).includes(v);
  const sameJson = (a, b) => JSON.stringify(a) === JSON.stringify(b);

  /* The state of a page without any choice of the user: the first (cheapest) alternative selected, the cheapest ones compared. */
  const defaults = (ctx) => {
    const alts = list(ctx.altIds);
    return {
      lang: ctx.defaultLang || 'en', theme: 'auto',
      selectedAlt: alts.length ? alts[0] : null, node: null,
      showOver: true, metric: 'usd', sort: 'cost', cmpGroup: 'phase', group: 'phase', contMetric: 'storage',
      compared: ordered(list(ctx.cheapestIds), ctx),
      filters: {offProviders: [], kind: '', region: ''},
      sim: {runs: Simulation.DEFAULTS.runs, days: Simulation.DEFAULTS.days, pattern: Simulation.DEFAULTS.pattern,
        hours: Simulation.DEFAULTS.hours, disc: Simulation.DEFAULTS.disc, buy: Simulation.DEFAULTS.buy}
    };
  };

  /* Ids without duplicates or unknown ones, in the order of the page (the order of the alternatives). */
  const ordered = (ids, ctx) => list(ctx.altIds).filter((id) => has(ids, id));

  /* Keeps only the valid part of a patch: unknown keys, unknown ids and out of range numbers are dropped. */
  const sanitize = (patch, ctx) => {
    const out = {};
    const p = patch ?? {};
    if (has(ctx.langs, p.lang)) { out.lang = p.lang; }
    if (has(ctx.themes, p.theme)) { out.theme = p.theme; }
    if (has(ctx.altIds, p.selectedAlt)) { out.selectedAlt = p.selectedAlt; }
    if (p.node === null || has(ctx.nodeIds, p.node)) { out.node = p.node; }
    if (typeof p.showOver === 'boolean') { out.showOver = p.showOver; }
    for (const key of Object.keys(ENUMS)) { if (has(ENUMS[key], p[key])) { out[key] = p[key]; } }
    if (Array.isArray(p.compared)) { out.compared = ordered(p.compared, ctx); }
    if (p.filters && typeof p.filters === 'object') { out.filters = sanitizeFilters(p.filters, ctx); }
    if (p.sim && typeof p.sim === 'object') { out.sim = sanitizeSim(p.sim, ctx); }
    return out;
  };

  const sanitizeFilters = (f, ctx) => {
    const out = {};
    if (Array.isArray(f.offProviders)) { out.offProviders = list(ctx.providers).filter((name) => has(f.offProviders, name)); }
    if (f.kind === '' || has(ctx.kinds, f.kind)) { out.kind = f.kind; }
    if (f.region === '' || has(ctx.regions, f.region)) { out.region = f.region; }
    return out;
  };

  const sanitizeSim = (sim, ctx) => {
    const out = {};
    for (const key of SIM_NUMBERS) {
      const value = sim[key];
      const numeric = typeof value === 'number' || (typeof value === 'string' && /^[+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:[eE][+-]?\d+)?$/.test(value.trim()));
      if (numeric && Number.isFinite(Number(value)) && Simulation.inRange(key, Number(value))) { out[key] = Number(value); }
    }
    if (has(Simulation.PATTERNS, sim.pattern)) { out.pattern = sim.pattern; }
    if (sim.buy === 'od' || has(ctx.buyKeys, sim.buy)) { out.buy = sim.buy; }
    return out;
  };

  /* A complete patch for a state read from a link: what the link does not say is the default, except the keys in `keep`
     (language and theme of the user, which are not part of a navigation). */
  const resolve = (patch, ctx, keep) => {
    const base = defaults(ctx);
    const clean = sanitize(patch, ctx);
    const kept = sanitize(keep ?? {}, ctx);
    const out = {...base, ...kept, ...clean};
    out.filters = {...base.filters, ...clean.filters};
    out.sim = {...base.sim, ...clean.sim};
    return out;
  };

  const freezeState = (value) => {
    for (const key of Object.keys(value)) {
      if (value[key] && typeof value[key] === 'object' && !Object.isFrozen(value[key])) { freezeState(value[key]); }
    }
    return Object.freeze(value);
  };

  const create = (ctx) => {
    let state = freezeState({...defaults(ctx), ...sanitize({lang: ctx.lang}, ctx)});

    /* Applies the valid part of a patch (filters and sim merge key by key) and returns the top level keys that changed. */
    const update = (patch) => {
      const clean = sanitize(patch, ctx);
      const next = {...state};
      const changed = [];
      for (const key of Object.keys(clean)) {
        const value = key === 'filters' || key === 'sim' ? {...state[key], ...clean[key]} : clean[key];
        if (!sameJson(value, state[key])) { next[key] = value; changed.push(key); }
      }
      if (changed.length) { state = freezeState(next); }
      return changed;
    };

    return {
      get: () => state,
      update,
      ctx
    };
  };

  return {create, defaults, sanitize, resolve};
})();
