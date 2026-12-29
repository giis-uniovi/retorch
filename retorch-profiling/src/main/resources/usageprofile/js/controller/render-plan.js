/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const RenderPlan = (() => {
  /* The units of rendering, in the order they are rendered (a partial render of a view is a unit of its own). */
  const UNIT_ORDER = ['header', 'usage', 'graph', 'panel', 'panelCost', 'panelChart', 'alternatives', 'table', 'compare', 'detail', 'sim'];
  const EVERYTHING = UNIT_ORDER.filter((u) => u !== 'panelCost' && u !== 'panelChart');
  /* What each key of the state changes on the page. Language and theme change the texts and the colours of every view. */
  const KEY_UNITS = {
    lang: EVERYTHING, theme: EVERYTHING,
    selectedAlt: ['table', 'detail', 'panelCost'], node: ['graph', 'panel'],
    showOver: ['alternatives'], metric: ['alternatives'], sort: ['alternatives', 'table'], filters: ['alternatives', 'table'],
    compared: ['table', 'compare'], cmpGroup: ['compare'], group: ['detail'], contMetric: ['panelChart'], sim: ['sim']
  };
  /* The units whose charts depend on the container width and on the root font size. */
  const CHART_UNITS = ['usage', 'graph', 'panelChart', 'alternatives', 'compare', 'detail', 'sim'];
  const plan = (keys, skip) => units(keys.reduce((all, key) => [...all, ...(KEY_UNITS[key] || [])], []), skip);
  const units = (requested, skip) => {
    const omitted = skip || [];
    const wanted = UNIT_ORDER.filter((unit) => requested.includes(unit) && !omitted.includes(unit));
    return wanted.filter((unit) => !wanted.includes('panel') || (unit !== 'panelCost' && unit !== 'panelChart'));
  };
  return {plan, units, everything: EVERYTHING, charts: CHART_UNITS};
})();
