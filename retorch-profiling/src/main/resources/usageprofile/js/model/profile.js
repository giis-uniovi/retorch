/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const Profile = (() => {
  /* ---- one page ---- */
  const create = (data) => {
    const alts = data.alternatives;
    const {meta} = data;
    const graphNodes = data.graph ? data.graph.nodes : [];
    const providers = [...new Set(alts.map((a) => a.provider))];
    const regions = [...new Set(alts.map((a) => a.region))].sort(CostAnalysis.byText);
    const vmRegions = new Map();
    for (const a of alts.filter((a) => a.kind === 'VM')) {
      if (!vmRegions.has(a.provider)) { vmRegions.set(a.provider, new Set()); }
      vmRegions.get(a.provider).add(a.region);
    }
    const multiRegion = [...vmRegions.values()].some((regions) => regions.size > 1);
    const find = (id) => altById.get(id) || null;
    const label = (a) => {
      const region = multiRegion ? ` [${a.region}]` : '';
      return `${a.provider} · ${a.label}${region}`;
    };
    const costs = CostAnalysis.create(meta);
    const layout = data.graph ? ExecutionGraph.ganttLayout(graphNodes) : null;
    const altById = new Map(alts.map((a) => [a.id, a]));
    const nodeById = new Map(graphNodes.map((n) => [n.id, n]));

    /* Alternatives that pass the filter {offProviders: hidden providers (array or Set), kind, region} (empty kind / region = any). */
    const filtered = (filter) => {
      const f = filter ?? {};
      const hidden = new Set(f.offProviders || []);
      return alts.filter((a) => !hidden.has(a.provider) && (!f.kind || a.kind === f.kind) && (!f.region || a.region === f.region));
    };

    return {
      data,
      meta,
      providers: () => providers,
      regions: () => regions,
      /* The kinds that the alternatives have, in meta order. */
      kinds: () => meta.kinds.filter((k) => alts.some((a) => a.kind === k)),
      alternatives: filtered,
      all: () => alts,
      find,
      label,
      sorted: costs.sorted,
      idle: costs.idle,
      cheapest: (n) => CostAnalysis.cheapest(alts, n),
      chartRows: (list, opts) => costs.chartRows(list, label, opts),
      tjobCost: costs.tjobCost,
      duration: ExecutionGraph.duration,
      measured: ExecutionGraph.measured,
      containerTotals: StorageAnalysis.containerTotals,
      costBy: costs.costBy,
      matrix: costs.matrix,
      costTable: costs.costTable,
      nodes: () => graphNodes,
      node: (id) => nodeById.get(id) || null,
      ganttLayout: () => layout || ExecutionGraph.ganttLayout(graphNodes),
      /* Seconds the execution graph spans (0 without graph). */
      span: () => layout ? layout.span : 0,
      /* Cost items of the TJob in an alternative. */
      tjobItems: (a, id) => a ? a.items.filter((i) => i.tjob === id) : []
    };
  };

  return {create};
})();
