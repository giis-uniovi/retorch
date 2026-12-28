/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const RenderPlan = (function () {
  /* The units of rendering, in the order they are rendered (a partial render of a view is a unit of its own). */
  const UNIT_ORDER = ['header', 'usage', 'graph', 'panel', 'panelCost', 'panelChart', 'alternatives', 'table', 'compare', 'detail', 'sim'];
  const EVERYTHING = UNIT_ORDER.filter(function (u) { return u !== 'panelCost' && u !== 'panelChart'; });
  /* What each key of the state changes on the page. Language and theme change the texts and the colours of every view. */
  const KEY_UNITS = {
    lang: EVERYTHING, theme: EVERYTHING,
    selectedAlt: ['table', 'detail', 'panelCost'], node: ['graph', 'panel'],
    showOver: ['alternatives'], metric: ['alternatives'], sort: ['alternatives', 'table'], filters: ['alternatives', 'table'],
    compared: ['table', 'compare'], cmpGroup: ['compare'], group: ['detail'], contMetric: ['panelChart'], sim: ['sim']
  };
  /* The units whose charts depend on the container width and on the root font size. */
  const CHART_UNITS = ['usage', 'graph', 'panelChart', 'alternatives', 'compare', 'detail', 'sim'];
  function plan(keys, skip) {
    return units(keys.reduce(function (all, key) { return all.concat(KEY_UNITS[key] || []); }, []), skip);
  }
  function units(requested, skip) {
    const omitted = skip || [];
    const wanted = UNIT_ORDER.filter(function (unit) { return requested.indexOf(unit) >= 0 && omitted.indexOf(unit) < 0; });
    return wanted.filter(function (unit) { return wanted.indexOf('panel') < 0 || (unit !== 'panelCost' && unit !== 'panelChart'); });
  }
  return {plan: plan, units: units, everything: EVERYTHING, charts: CHART_UNITS};
})();
