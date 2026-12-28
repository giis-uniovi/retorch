/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const ChartEngine = (function () {
  function create(provider) {
    const instances = {};
    function get(id) { return instances[id]; }

    function themed(option, f) {
      const c = Theme.colors();
      const base = {
        backgroundColor: 'transparent', textStyle: {color: c.muted, fontSize: f.text}, animation: false,
        tooltip: {backgroundColor: c.card, borderColor: c.line, confine: true, textStyle: {color: c.fg, fontSize: f.tip}}
      };
      const merged = Object.assign({}, base, option);
      merged.tooltip = Object.assign({}, base.tooltip, option.tooltip);
      merged.tooltip.textStyle = Object.assign({}, base.tooltip.textStyle, merged.tooltip.textStyle);
      return merged;
    }

    /* Text alternative of a chart: role img + aria-label on its container. */
    function describe(id, text) {
      const node = document.getElementById(id);
      node.setAttribute('role', 'img');
      node.setAttribute('aria-label', text);
    }

    /* Hides the tooltip before disposing: a pending tooltip update on a disposed instance throws. */
    function discard(chart) {
      try { chart.dispatchAction({type: 'hideTip'}); } catch (e) { /* already disposed */ }
      chart.dispose();
    }

    /* A fresh ECharts instance per render: reusing one with setOption(option, true) leaves a stale tooltip that throws on
       the next hover, and it also drops every handler registered on the old instance. */
    function mk(id, option, description) {
      if (instances[id]) { discard(instances[id]); }
      const chart = instances[id] = provider.init(document.getElementById(id));
      chart.setOption(themed(option, ChartStyle.fonts(id)));
      if (description) { describe(id, description); }
      return chart;
    }

    /* Adapts a chart to the size of its container (what a resize needs when the text sizes do not change). */
    function resize(id) {
      if (instances[id] && document.getElementById(id)) { instances[id].resize(); }
    }

    function resizeAll() { Object.keys(instances).forEach(resize); }

    /* Releases the chart of an element that is going away (the panel of the TJob closes). */
    function dispose(id) {
      if (instances[id]) { discard(instances[id]); delete instances[id]; }
    }

    /* Sets the container height first so that ECharts measures the final size. */
    function setHeight(id, px) {
      document.getElementById(id).style.height = px + 'px';
      if (instances[id]) { instances[id].resize(); }
    }

    return {get: get, mk: mk, resize: resize, resizeAll: resizeAll, dispose: dispose, setHeight: setHeight, describe: describe};
  }
  return {create: create};
})();
