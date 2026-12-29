/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const CostAnalysis = (() => {
  /* Order of texts by their code units, the same whatever the language of the browser. */
  const byText = (a, b) => {
    if (a === b) { return 0; }
    return a < b ? -1 : 1;
  };

  const unique = (list) => [...new Set(list)];
  /* Cost by two dimensions: rows and cols are the keys, values[col][row] the cost. */
  const matrix = (a, rowDim, colDim, rowKeys, colKeys) => {
    const cells = new Map();
    for (const item of a.items) {
      const col = item[colDim], row = item[rowDim];
      if (!cells.has(col)) { cells.set(col, new Map()); }
      const values = cells.get(col);
      values.set(row, (values.has(row) ? values.get(row) : 0) + item.cost);
    }
    return {rows: rowKeys, cols: colKeys, values: colKeys.map((c) => rowKeys.map((r) => cells.has(c) && cells.get(c).has(r) ? cells.get(c).get(r) : 0))};
  };

  const IDLE_PHASE = 'oversubscription';
  const CHEAPEST_COUNT = 5;
  /* ---- costs ---- */
  const cheapest = (alts, n) => [...alts].sort((a, b) => a.total - b.total).slice(0, n ?? CHEAPEST_COUNT);

  const create = (meta) => {
    const cache = new WeakMap();
    const totals = (a, dim) => {
      let dimensions = cache.get(a);
      if (!dimensions) { dimensions = new Map(); cache.set(a, dimensions); }
      if (!dimensions.has(dim)) {
        const result = new Map();
        for (const item of a.items) {
          const key = item[dim];
          result.set(key, (result.has(key) ? result.get(key) : 0) + item.cost);
        }
        dimensions.set(dim, result);
      }
      return dimensions.get(dim);
    };
    const idleCost = (alt) => totals(alt, 'phase').get(IDLE_PHASE) || 0;

    const tjobCost = (alt, id) => {
      const byPhase = new Map();
      let total = 0;
      if (alt) {
        for (const item of alt.items) {
          if (item.tjob !== id) { continue; }
          total += item.cost;
          byPhase.set(item.phase, (byPhase.get(item.phase) || 0) + item.cost);
        }
      }
      return {total, rows: meta.phases.map((phase) => ({phase, cost: byPhase.get(phase) || 0}))};
    };

    /* Cost of an alternative split by 'phase', 'tjob' or 'object': [{key, cost}] in display order (phases and objects as in
       meta, TJobs by name); only the keys that have items. */
    const costBy = (a, dim) => {
      const values = totals(a, dim);
      const fixed = {phase: meta.phases, object: meta.objects}[dim];
      const keys = fixed || [...values.keys()].sort(byText);
      return keys.filter((k) => values.has(k))
        .map((k) => ({key: k, cost: values.get(k)}));
    };

    /* Cost of every alternative split by 'phase' or 'tjob': {keys, values: {key: [cost per alternative]}} (all the keys; the
       ones without cost in any alternative have only zeros). */
    const costTable = (list, dim) => {
      const columns = list.map((a) => totals(a, dim));
      const keys = dim === 'phase' ? meta.phases
        : unique(columns.flatMap((column) => [...column.keys()])).sort(byText);
      const values = Object.create(null);
      for (const k of keys) { values[k] = columns.map((column) => column.has(k) ? column.get(k) : 0); }
      return {keys, values};
    };

    const sorted = (alts, by) => {
      const order = {
        cost: (a, b) => a.total - b.total,
        provider: (a, b) => a.provider.localeCompare(b.provider) || a.total - b.total,
        over: (a, b) => idleCost(b) - idleCost(a)
      };
      return [...alts].sort(order[by] || order.cost);
    };

    /* Rows of the alternatives chart: {label, provider, kind, used, over} in USD or in % of the cheapest shown (opts: {showOver, metric: 'usd'|'pct'}). */
    const chartRows = (alts, labelOf, opts) => {
      const shown = (a) => opts.showOver ? a.total : a.total - idleCost(a);
      const base = Math.min(...alts.map(shown), Infinity);
      const scale = (v) => opts.metric === 'pct' && base > 0 ? 100 * v / base : v;
      return alts.map((a) => ({label: labelOf(a), provider: a.provider, kind: a.kind, used: scale(a.total - idleCost(a)), over: opts.showOver ? scale(idleCost(a)) : 0}));
    };

    return {costBy, matrix, costTable, tjobCost, idle: idleCost, sorted, chartRows};
  };
  return {create, byText, cheapest, IDLE_PHASE};
})();
