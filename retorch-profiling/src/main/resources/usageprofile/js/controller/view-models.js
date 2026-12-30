/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const ViewModels = (() => {
  const key = (entry) => entry.key;

  const create = (deps) => {
    const {data} = deps, {profile} = deps, {context} = deps;
    const {state} = deps, {act} = deps, {simulation} = deps;
    let cachedFilters = null;
    let cachedSort = null;
    let cachedAlternatives = null;

    // State retains unchanged filter objects, so the table and the chart share a single sort.
    const visibleAlternatives = () => {
      const current = state();
      if (cachedFilters !== current.filters || cachedSort !== current.sort) {
        cachedFilters = current.filters;
        cachedSort = current.sort;
        cachedAlternatives = profile.sorted(profile.alternatives(cachedFilters), cachedSort);
      }
      return cachedAlternatives;
    };

    const header = () => ({
        lang: state().lang, theme: state().theme, plan: data.plan, pricesFetchedAt: data.pricesFetchedAt,
        sut: data.sut ?? {}, warnings: data.warnings,
        kpis: {durationSec: data.durationSec, peakCpu: data.peakCpu, peakMemGb: data.peakMemGb,
          peakDiskGb: data.peakDiskGb, alternatives: data.alternatives.length}
      });

    const alternatives = () => {
      const current = state();
      const alts = visibleAlternatives();
      const hidden = new Set(current.filters.offProviders);
      return {
        providers: profile.providers().map((name) => ({name, on: !hidden.has(name)})),
        kinds: profile.kinds(), regions: profile.regions(), filters: current.filters,
        showOver: current.showOver, metric: current.metric, sort: current.sort,
        rows: profile.chartRows(alts, {showOver: current.showOver, metric: current.metric}),
        ids: alts.map((alt) => alt.id),
        onSelect: (id) => { act({selectedAlt: id}, {announce: 'alt'}); }
      };
    };

    const table = () => {
      const current = state();
      const compared = new Set(current.compared);
      return {rows: visibleAlternatives().map((alt) => {
        const over = profile.idle(alt);
        return {id: alt.id, label: profile.label(alt), provider: alt.provider, kind: alt.kind, region: alt.region,
          total: alt.total, used: alt.total - over, over, picked: alt.id === current.selectedAlt, compared: compared.has(alt.id)};
      })};
    };

    const compare = () => {
      const compared = new Set(state().compared);
      const alts = data.alternatives.filter((alt) => compared.has(alt.id));
      const costs = profile.costTable(alts, state().cmpGroup);
      return {
        count: alts.length, group: state().cmpGroup, labels: alts.map(profile.label),
        providers: alts.map((alt) => alt.provider), kinds: alts.map((alt) => alt.kind),
        keys: costs.keys, values: costs.values
      };
    };

    const detail = () => {
      const alt = profile.find(state().selectedAlt);
      if (!alt) { return {alt: null}; }
      const phases = profile.costBy(alt, 'phase').filter((entry) => entry.cost > 0);
      const objects = profile.costBy(alt, 'object');
      const byPhase = state().group === 'phase';
      const grid = byPhase ? profile.matrix(alt, 'tjob', 'phase', profile.costBy(alt, 'tjob').map(key), phases.map(key))
        : profile.matrix(alt, 'phase', 'object', phases.map(key), objects.map(key));
      return {alt, label: profile.label(alt), over: profile.idle(alt), group: state().group, phases,
        objects, categories: grid.rows, stackKeys: grid.cols, values: grid.values};
    };

    const graph = () => ({layout: profile.ganttLayout(), nodeId: state().node,
        onSelect: (id) => { act({node: id}, {announce: 'node'}); }});

    const panel = () => {
      const node = profile.node(state().node);
      if (!node) { return {node: null}; }
      const alt = profile.find(state().selectedAlt);
      return {
        node, label: alt ? profile.label(alt) : '', provider: alt ? alt.provider : '', kind: alt ? alt.kind : '',
        cost: profile.tjobCost(alt, node.id), duration: profile.duration(node), measured: profile.measured(node),
        containerTotals: profile.containerTotals(node.containers || []), contMetric: state().contMetric
      };
    };

    const sim = () => {
      const params = state().sim;
      const storage = new Map(data.alternatives.map((alt) => [alt, simulation.calc.storageRun(alt)]));
      const model = simulation.compute(data.alternatives, data.durationSec, params, storage);
      const maxRuns = simulation.calc.maxRuns(data.durationSec, simulation.DAY_HOURS);
      const xs = simulation.range(simulation.runAxis(params, maxRuns));
      const series = model.rows.slice(0, simulation.MAX_CURVES).map((row) => ({row, lines: simulation.curves(row, params, xs, data.durationSec, storage.get(row.alt))}));
      return {
        sim: params, model, breakEven: simulation.breakEvenRows(data.alternatives, data.durationSec, params, storage),
        hasReservations: context.buyKeys.length > 0, buyKeys: ['od', ...context.buyKeys], durationSec: data.durationSec,
        labelOf: profile.label, chart: {xs, series}
      };
    };

    return {visibleAlternatives, header, alternatives, table,
      compare, detail, graph, panel, sim};
  };
  return {create};
})();
