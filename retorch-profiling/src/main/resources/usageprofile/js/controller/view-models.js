/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const ViewModels = (function () {
  function create(deps) {
    const data = deps.data, profile = deps.profile, context = deps.context;
    const state = deps.state, act = deps.act, simulation = deps.simulation;
    let cachedFilters = null;
    let cachedSort = null;
    let cachedAlternatives = null;

    // State retains unchanged filter objects, so the table and the chart share a single sort.
    function visibleAlternatives() {
      const current = state();
      if (cachedFilters !== current.filters || cachedSort !== current.sort) {
        cachedFilters = current.filters;
        cachedSort = current.sort;
        cachedAlternatives = profile.sorted(profile.alternatives(cachedFilters), cachedSort);
      }
      return cachedAlternatives;
    }

    function header() {
      return {
        lang: state().lang, theme: state().theme, plan: data.plan, pricesFetchedAt: data.pricesFetchedAt,
        sut: data.sut || {}, warnings: data.warnings,
        kpis: {durationSec: data.durationSec, peakCpu: data.peakCpu, peakMemGb: data.peakMemGb,
          peakDiskGb: data.peakDiskGb, alternatives: data.alternatives.length}
      };
    }

    function alternatives() {
      const current = state();
      const alts = visibleAlternatives();
      const hidden = new Set(current.filters.offProviders);
      return {
        providers: profile.providers().map(function (name) { return {name: name, on: !hidden.has(name)}; }),
        kinds: profile.kinds(), regions: profile.regions(), filters: current.filters,
        showOver: current.showOver, metric: current.metric, sort: current.sort,
        rows: profile.chartRows(alts, {showOver: current.showOver, metric: current.metric}),
        ids: alts.map(function (alt) { return alt.id; }),
        onSelect: function (id) { act({selectedAlt: id}, {announce: 'alt'}); }
      };
    }

    function table() {
      const current = state();
      const compared = new Set(current.compared);
      return {rows: visibleAlternatives().map(function (alt) {
        const over = profile.idle(alt);
        return {id: alt.id, label: profile.label(alt), provider: alt.provider, kind: alt.kind, region: alt.region,
          total: alt.total, used: alt.total - over, over: over, picked: alt.id === current.selectedAlt, compared: compared.has(alt.id)};
      })};
    }

    function compare() {
      const compared = new Set(state().compared);
      const alts = data.alternatives.filter(function (alt) { return compared.has(alt.id); });
      const costs = profile.costTable(alts, state().cmpGroup);
      return {
        count: alts.length, group: state().cmpGroup, labels: alts.map(profile.label),
        providers: alts.map(function (alt) { return alt.provider; }), kinds: alts.map(function (alt) { return alt.kind; }),
        keys: costs.keys, values: costs.values
      };
    }

    function detail() {
      const alt = profile.find(state().selectedAlt);
      if (!alt) { return {alt: null}; }
      const phases = profile.costBy(alt, 'phase').filter(function (entry) { return entry.cost > 0; });
      const objects = profile.costBy(alt, 'object');
      const byPhase = state().group === 'phase';
      const key = function (entry) { return entry.key; };
      const grid = byPhase ? profile.matrix(alt, 'tjob', 'phase', profile.costBy(alt, 'tjob').map(key), phases.map(key))
        : profile.matrix(alt, 'phase', 'object', phases.map(key), objects.map(key));
      return {alt: alt, label: profile.label(alt), over: profile.idle(alt), group: state().group, phases: phases,
        objects: objects, categories: grid.rows, stackKeys: grid.cols, values: grid.values};
    }

    function graph() {
      return {layout: profile.ganttLayout(), nodeId: state().node,
        onSelect: function (id) { act({node: id}, {announce: 'node'}); }};
    }

    function panel() {
      const node = profile.node(state().node);
      if (!node) { return {node: null}; }
      const alt = profile.find(state().selectedAlt);
      return {
        node: node, label: alt ? profile.label(alt) : '', provider: alt ? alt.provider : '', kind: alt ? alt.kind : '',
        cost: profile.tjobCost(alt, node.id), duration: profile.duration(node), measured: profile.measured(node),
        containerTotals: profile.containerTotals(node.containers || []), contMetric: state().contMetric
      };
    }

    function sim() {
      const params = state().sim;
      const model = simulation.compute(data.alternatives, data.durationSec, params);
      const maxRuns = simulation.calc.maxRuns(data.durationSec, simulation.DAY_HOURS);
      const xs = simulation.range(simulation.runAxis(params, maxRuns));
      const series = model.rows.slice(0, simulation.MAX_CURVES).map(function (row) {
        return {row: row, lines: simulation.curves(row, params, xs, data.durationSec)};
      });
      return {
        sim: params, model: model, breakEven: simulation.breakEvenRows(data.alternatives, data.durationSec, params),
        hasReservations: context.buyKeys.length > 0, buyKeys: ['od'].concat(context.buyKeys), durationSec: data.durationSec,
        labelOf: profile.label, chart: {xs: xs, series: series}
      };
    }

    return {visibleAlternatives: visibleAlternatives, header: header, alternatives: alternatives, table: table,
      compare: compare, detail: detail, graph: graph, panel: panel, sim: sim};
  }
  return {create: create};
})();
