/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const CostAnalysis = (function () {
  const IDLE_PHASE = 'oversubscription';
  const CHEAPEST_COUNT = 5;
  /* ---- costs ---- */
  /* Sum of the cost of the items that satisfy pred (all of them without pred). */
  function sum(items, pred) {
    return items.reduce(function (s, i) { return !pred || pred(i) ? s + i.cost : s; }, 0);
  }

  /* Cost of the part of the VM that no TJob used. */
  function idle(a) { return sum(a.items, function (i) { return i.phase === IDLE_PHASE; }); }

  function sorted(alts, by, getIdle) {
    const over = getIdle || idle;
    const order = {
      cost: function (a, b) { return a.total - b.total; },
      provider: function (a, b) { return a.provider.localeCompare(b.provider) || a.total - b.total; },
      over: function (a, b) { return over(b) - over(a); }
    };
    return alts.slice().sort(order[by] || order.cost);
  }

  function cheapest(alts, n) {
    return alts.slice().sort(function (a, b) { return a.total - b.total; }).slice(0, n === undefined ? CHEAPEST_COUNT : n);
  }

  /* Rows of the alternatives chart: {label, provider, kind, used, over} in USD or in % of the cheapest shown (opts: {showOver, metric: 'usd'|'pct'}). */
  function chartRows(alts, labelOf, opts, getIdle) {
    const over = getIdle || idle;
    const shown = function (a) { return opts.showOver ? a.total : a.total - over(a); };
    const base = Math.min.apply(null, alts.map(shown).concat([Infinity]));
    const scale = function (v) { return opts.metric === 'pct' && base > 0 ? 100 * v / base : v; };
    return alts.map(function (a) { return {label: labelOf(a), provider: a.provider, kind: a.kind, used: scale(a.total - over(a)), over: opts.showOver ? scale(over(a)) : 0}; });
  }

  function create(meta) {
    const unique = function (list) { return Array.from(new Set(list)); };
    const cache = new WeakMap();
    function totals(a, dim) {
      let dimensions = cache.get(a);
      if (!dimensions) { dimensions = new Map(); cache.set(a, dimensions); }
      if (!dimensions.has(dim)) {
        const result = new Map();
        a.items.forEach(function (item) {
          const key = item[dim];
          result.set(key, (result.has(key) ? result.get(key) : 0) + item.cost);
        });
        dimensions.set(dim, result);
      }
      return dimensions.get(dim);
    }
    function idleCost(alt) { return totals(alt, 'phase').get(IDLE_PHASE) || 0; }

    function tjobCost(alt, id) {
      const byPhase = new Map();
      let total = 0;
      if (alt) {
        alt.items.forEach(function (item) {
          if (item.tjob !== id) { return; }
          total += item.cost;
          byPhase.set(item.phase, (byPhase.get(item.phase) || 0) + item.cost);
        });
      }
      return {total: total, rows: meta.phases.map(function (phase) {
        return {phase: phase, cost: byPhase.get(phase) || 0};
      })};
    }

    /* Cost of an alternative split by 'phase', 'tjob' or 'object': [{key, cost}] in display order (phases and objects as in
       meta, TJobs by name); only the keys that have items. */
    function costBy(a, dim) {
      const values = totals(a, dim);
      const keys = dim === 'phase' ? meta.phases : dim === 'object' ? meta.objects : Array.from(values.keys()).sort();
      return keys.filter(function (k) { return values.has(k); })
        .map(function (k) { return {key: k, cost: values.get(k)}; });
    }

    /* Cost by two dimensions: rows and cols are the keys, values[col][row] the cost. */
    function matrix(a, rowDim, colDim, rowKeys, colKeys) {
      const cells = new Map();
      a.items.forEach(function (item) {
        const col = item[colDim], row = item[rowDim];
        if (!cells.has(col)) { cells.set(col, new Map()); }
        const values = cells.get(col);
        values.set(row, (values.has(row) ? values.get(row) : 0) + item.cost);
      });
      return {rows: rowKeys, cols: colKeys, values: colKeys.map(function (c) {
        return rowKeys.map(function (r) { return cells.has(c) && cells.get(c).has(r) ? cells.get(c).get(r) : 0; });
      })};
    }

    /* Cost of every alternative split by 'phase' or 'tjob': {keys, values: {key: [cost per alternative]}} (all the keys; the
       ones without cost in any alternative have only zeros). */
    function costTable(list, dim) {
      const columns = list.map(function (a) { return totals(a, dim); });
      const keys = dim === 'phase' ? meta.phases
        : unique([].concat.apply([], columns.map(function (column) { return Array.from(column.keys()); }))).sort();
      const values = Object.create(null);
      keys.forEach(function (k) { values[k] = columns.map(function (column) { return column.has(k) ? column.get(k) : 0; }); });
      return {keys: keys, values: values};
    }

    return {
      costBy: costBy, matrix: matrix, costTable: costTable, tjobCost: tjobCost, idle: idleCost,
      sorted: function (alts, by) { return sorted(alts, by, idleCost); },
      chartRows: function (alts, label, opts) { return chartRows(alts, label, opts, idleCost); }
    };
  }
  return {create: create, sum: sum, idle: idle, sorted: sorted, cheapest: cheapest, chartRows: chartRows, IDLE_PHASE: IDLE_PHASE, CHEAPEST_COUNT: CHEAPEST_COUNT};
})();
