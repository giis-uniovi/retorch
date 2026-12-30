/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const ChartEngine = (() => {
  const themed = (option, f) => {
    const c = Theme.colors();
    const base = {
      backgroundColor: 'transparent', textStyle: {color: c.muted, fontSize: f.text}, animation: false,
      tooltip: {backgroundColor: c.card, borderColor: c.line, confine: true, textStyle: {color: c.fg, fontSize: f.tip}}
    };
    const merged = {...base, ...option};
    merged.tooltip = {...base.tooltip, ...option.tooltip};
    merged.tooltip.textStyle = {...base.tooltip.textStyle, ...merged.tooltip.textStyle};
    return merged;
  };
  /* Text alternative of a chart: role img + aria-label on its container. */
  const describe = (id, text) => {
    const node = document.getElementById(id);
    node.setAttribute('role', 'img');
    node.setAttribute('aria-label', text);
  };
  /* Hides the tooltip before disposing: a pending tooltip update on a disposed instance throws. */
  const discard = (chart) => {
    try { chart.dispatchAction({type: 'hideTip'}); } catch { /* already disposed */ }
    chart.dispose();
  };

  const create = (provider) => {
    const instances = {};
    const get = (id) => instances[id];

    /* A fresh ECharts instance per render: reusing one with setOption(option, true) leaves a stale tooltip that throws on
       the next hover, and it also drops every handler registered on the old instance. */
    const mk = (id, option, description) => {
      if (instances[id]) { discard(instances[id]); }
      const chart = instances[id] = provider.init(document.getElementById(id));
      chart.setOption(themed(option, ChartStyle.fonts(id)));
      if (description) { describe(id, description); }
      return chart;
    };

    /* Adapts a chart to the size of its container (what a resize needs when the text sizes do not change). */
    const resize = (id) => {
      if (instances[id] && document.getElementById(id)) { instances[id].resize(); }
    };

    const resizeAll = () => { for (const id of Object.keys(instances)) { resize(id); } };

    /* Releases the chart of an element that is going away (the panel of the TJob closes). */
    const dispose = (id) => {
      if (instances[id]) { discard(instances[id]); delete instances[id]; }
    };

    /* Sets the container height first so that ECharts measures the final size. */
    const setHeight = (id, px) => {
      document.getElementById(id).style.height = `${px}px`;
      if (instances[id]) { instances[id].resize(); }
    };

    return {get, mk, resizeAll, dispose, setHeight, describe};
  };
  return {create};
})();
