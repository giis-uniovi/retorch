/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const Profile = (function () {
  const IDLE_PHASE = CostAnalysis.IDLE_PHASE;
  const DEFAULT_META = {
    phases: ['coi-setup', 'tjob-setup', 'tjob-testexec', 'tjob-teardown', 'coi-teardown', IDLE_PHASE],
    kinds: ['VM', 'CONTAINER', 'BROWSER_SERVICE'],
    objects: ['compute', 'storage', 'browser']
  };
  /* The meta lists may be plain names or objects with the name in label / id / name; missing lists use the defaults. */
  function names(list, fallback) {
    if (!Array.isArray(list) || !list.length) { return fallback.slice(); }
    return list.map(function (e) { return typeof e === 'string' ? e : (e && (e.label || e.id || e.name || e.key)) || ''; }).filter(Boolean);
  }

  function metaOf(data) {
    const m = data.meta || {};
    return {phases: names(m.phases, DEFAULT_META.phases), kinds: names(m.kinds, DEFAULT_META.kinds), objects: names(m.objects, DEFAULT_META.objects)};
  }

  /* ---- one page ---- */
  function create(data) {
    const alts = data.alternatives;
    const meta = metaOf(data);
    const graphNodes = data.graph ? data.graph.nodes : [];
    const providers = Array.from(new Set(alts.map(function (a) { return a.provider; })));
    const regions = Array.from(new Set(alts.map(function (a) { return a.region; }))).sort();
    const vmRegions = new Map();
    alts.filter(function (a) { return a.kind === 'VM'; }).forEach(function (a) {
      if (!vmRegions.has(a.provider)) { vmRegions.set(a.provider, new Set()); }
      vmRegions.get(a.provider).add(a.region);
    });
    const multiRegion = Array.from(vmRegions.values()).some(function (regions) { return regions.size > 1; });
    const find = function (id) { return altById.get(id) || null; };
    const label = function (a) { return a.provider + ' · ' + a.label + (multiRegion ? ' [' + a.region + ']' : ''); };
    const costs = CostAnalysis.create(meta);
    const layout = data.graph ? ExecutionGraph.ganttLayout(graphNodes) : null;
    const altById = new Map(alts.map(function (a) { return [a.id, a]; }));
    const nodeById = new Map(graphNodes.map(function (n) { return [n.id, n]; }));

    /* Alternatives that pass the filter {offProviders: hidden providers (array or Set), kind, region} (empty kind / region = any). */
    function filtered(filter) {
      const f = filter || {};
      const hidden = new Set(f.offProviders || []);
      return alts.filter(function (a) {
        return !hidden.has(a.provider) && (!f.kind || a.kind === f.kind) && (!f.region || a.region === f.region);
      });
    }

    return {
      data: data,
      meta: meta,
      providers: function () { return providers; },
      regions: function () { return regions; },
      /* The kinds that the alternatives have, in meta order. */
      kinds: function () { return meta.kinds.filter(function (k) { return alts.some(function (a) { return a.kind === k; }); }); },
      alternatives: filtered,
      all: function () { return alts; },
      find: find,
      label: label,
      sorted: costs.sorted,
      idle: costs.idle,
      cheapest: function (n) { return CostAnalysis.cheapest(alts, n); },
      chartRows: function (list, opts) { return costs.chartRows(list, label, opts); },
      tjobCost: costs.tjobCost,
      duration: ExecutionGraph.duration,
      measured: ExecutionGraph.measured,
      containerTotals: StorageAnalysis.containerTotals,
      costBy: costs.costBy,
      matrix: costs.matrix,
      costTable: costs.costTable,
      nodes: function () { return graphNodes; },
      node: function (id) { return nodeById.get(id) || null; },
      ganttLayout: function () { return layout || ExecutionGraph.ganttLayout(graphNodes); },
      /* Seconds the execution graph spans (0 without graph). */
      span: function () { return layout ? layout.longest : 0; },
      /* Cost items of the TJob in an alternative. */
      tjobItems: function (a, id) { return a ? a.items.filter(function (i) { return i.tjob === id; }) : []; }
    };
  }

  return {create: create, sum: CostAnalysis.sum, idle: CostAnalysis.idle, sorted: CostAnalysis.sorted,
    cheapest: CostAnalysis.cheapest, chartRows: CostAnalysis.chartRows, ganttLayout: ExecutionGraph.ganttLayout,
    byStageThenStart: ExecutionGraph.byStageThenStart, measured: ExecutionGraph.measured, duration: ExecutionGraph.duration,
    total: StorageAnalysis.total, tjobStorage: StorageAnalysis.tjobStorage, isNum: ExecutionGraph.isNum,
    IDLE_PHASE: IDLE_PHASE, DEFAULT_META: DEFAULT_META, CHEAPEST_COUNT: CostAnalysis.CHEAPEST_COUNT};
})();
