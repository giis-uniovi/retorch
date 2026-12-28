/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const ChartTimeAxis = (function () {
  function create(getChart) {
    /* ---- shared time axis: the usage chart and the execution graph always show the same time span in the same pixels, so
       what a TJob does (graph) can be read against the resources used at that moment (usage). Same range, same left / right
       margins and the same zoom window (zooming one chart zooms the other). ---- */
    const TIME_CHARTS = ['usage', 'graphChart'];
    const timeAxisState = {span: 0, start: 0, end: 100, busy: false};

    function setTimeSpan(seconds) { timeAxisState.span = Math.max(1, seconds); }

    /* Pixel margins of the plot area, identical for every chart on the time axis. */
    function timeFrame(f) {
      return {left: Math.min(f.w * 0.3, f.root * (f.narrow ? 8 : 13)), right: f.root * (f.narrow ? 2.6 : 3.6)};
    }

    function timeAxis(f, extra) {
      const c = Theme.colors();
      return ChartStyle.axis(f, Object.assign({type: 'value', min: 0, max: timeAxisState.span, axisLabel: {color: c.muted, fontSize: f.text, hideOverlap: true, formatter: Fmt.dur}}, extra));
    }

    function timeZoom(f) {
      const c = Theme.colors();
      return [{type: 'inside', xAxisIndex: 0, start: timeAxisState.start, end: timeAxisState.end, filterMode: 'none', zoomOnMouseWheel: 'ctrl', moveOnMouseWheel: false, preventDefaultMouseMove: false},
        {type: 'slider', xAxisIndex: 0, start: timeAxisState.start, end: timeAxisState.end, height: f.root, bottom: f.root * 0.25, filterMode: 'none', borderColor: c.line, textStyle: {color: c.muted, fontSize: f.text}}];
    }

    /* Call after mk(): copies the zoom window of this chart to the other chart(s) on the time axis. */
    function linkZoom(id) {
      getChart(id).on('datazoom', function (e) {
        const z = e.batch ? e.batch[0] : e;
        if (timeAxisState.busy || z.start === undefined) { return; }
        timeAxisState.start = z.start;
        timeAxisState.end = z.end;
        timeAxisState.busy = true;
        try {
          TIME_CHARTS.forEach(function (other) {
            const target = getChart(other);
            if (other !== id && target) { target.dispatchAction({type: 'dataZoom', start: z.start, end: z.end}); }
          });
        } finally { timeAxisState.busy = false; }
      });
    }

    return {setTimeSpan: setTimeSpan, timeFrame: timeFrame, timeAxis: timeAxis, timeZoom: timeZoom, linkZoom: linkZoom};
  }
  return {create: create};
})();
