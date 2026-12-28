/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Chart builders use shared lifecycle, styles, patterns and time-axis collaborators. */
const Charts = (function () {
  const engine = ChartEngine.create(echarts);
  const time = ChartTimeAxis.create(engine.get);
  const mk = engine.mk, resize = engine.resize, resizeAll = engine.resizeAll, dispose = engine.dispose;
  const setHeight = engine.setHeight, describe = engine.describe;
  const setTimeSpan = time.setTimeSpan, timeFrame = time.timeFrame, timeAxis = time.timeAxis;
  const timeZoom = time.timeZoom, linkZoom = time.linkZoom;
  const fonts = ChartStyle.fonts, axis = ChartStyle.axis, legend = ChartStyle.legend;
  const ARIA_DECAL = ChartPatterns.ARIA_DECAL, decal = ChartPatterns.decal;
  const pattern = ChartPatterns.pattern, cyclePattern = ChartPatterns.cyclePattern;
  /* Semantic table with the data of a chart, inside a keyboard-scrollable labelled region. rows: [[rowHeader, cell...]] */
  function dataTable(id, caption, head, rows) {
    const capId = id + 'Cap';
    const th = head.map(function (h) { return Html.t`<th scope="col">${h}</th>`; });
    const tr = rows.map(function (r) {
      return Html.t`<tr><th scope="row">${r[0]}</th>${r.slice(1).map(function (v) { return Html.t`<td>${v}</td>`; })}</tr>`;
    });
    Html.set(document.getElementById(id), Html.t`<div class="data-scroll" role="region" tabindex="0" aria-labelledby="${capId}"><table><caption id="${capId}" class="vh">${
      caption}</caption><thead><tr>${th}</tr></thead><tbody>${tr}</tbody></table></div>`);
  }

  /* ---- charts ---- */
  const stat = function (values) {
    const peak = values.length ? Math.max.apply(null, values) : 0;
    return {peak: peak, avg: values.length ? values.reduce(function (s, v) { return s + v; }, 0) / values.length : 0};
  };

  function usageSummary(timeline) {
    const rows = [['usage.cpu', timeline.cpu], ['usage.mem', timeline.memGb], ['usage.disk', timeline.diskGb]].map(function (r) {
      const s = stat(r[1]);
      return {name: I18n.t(r[0]), peak: s.peak, avg: s.avg};
    });
    const text = I18n.t('usage.title') + '. ' + I18n.t('desc.usage', {dur: Fmt.dur(timeline.t.length ? timeline.t[timeline.t.length - 1] : 0),
      cpu: Fmt.num(rows[0].peak, 2), mem: Fmt.num(rows[1].peak, 2), disk: Fmt.num(rows[2].peak, 2)});
    describe('usage', text);
    dataTable('usageData', I18n.t('usage.title'), [I18n.t('data.metric'), I18n.t('data.peak'), I18n.t('data.avg')],
      rows.map(function (r) { return [r.name, Fmt.num(r.peak, 2), Fmt.num(r.avg, 2)]; }));
  }

  function usage(timeline) {
    const colors = Theme.colors().series;
    const f = fonts('usage');
    const c = Theme.colors();
    const frame = timeFrame(f);
    const xy = function (values) { return values.map(function (v, i) { return [timeline.t[i], v]; }); };
    const line = function (key, nameKey, data, extra) {
      return Object.assign({name: I18n.t(nameKey), type: 'line', showSymbol: false, data: data, color: colors[key], lineStyle: {width: 2}}, extra);
    };
    const chart = mk('usage', {
      tooltip: {trigger: 'axis', valueFormatter: function (v) { return Fmt.num(v, 2); }}, legend: legend(f, {top: 0}),
      grid: {left: frame.left, right: frame.right, top: f.root * 3, bottom: f.root * 3.4},
      xAxis: timeAxis(f, {splitLine: {show: false}}),
      yAxis: [axis(f, {type: 'value', name: I18n.t('usage.axisLeft'), nameGap: f.root * 0.6, nameTextStyle: {color: c.muted, fontSize: f.text, align: 'left'}}),
        axis(f, {type: 'value', name: I18n.t('usage.axisRight'), splitLine: {show: false}, nameGap: f.root * 0.6, nameTextStyle: {color: c.muted, fontSize: f.text, align: 'right'}})],
      // The wheel zooms only with Ctrl and touch drags are not captured, so the chart never traps page scrolling.
      dataZoom: timeZoom(f),
      series: [
        line('cpu', 'usage.cpu', xy(timeline.cpu)), line('mem', 'usage.mem', xy(timeline.memGb), {lineStyle: {width: 2, type: 'dashed'}}),
        line('disk', 'usage.disk', xy(timeline.diskGb), {yAxisIndex: 1, lineStyle: {width: 2, type: 'dotted'}})]
    });
    linkZoom('usage');
    usageSummary(timeline);
    return chart;
  }

  /* rows: [{label, provider, kind, used, over}] already sorted and converted to the metric; opts: {showOver, pct, onClick(index)}. */
  function alternatives(rows, opts) {
    const f = fonts('compare');
    const formatter = opts.pct ? Fmt.pct : Fmt.usd;
    const series = [{name: I18n.t('alt.used'), type: 'bar', stack: 'cost', color: Theme.colors().series.used, itemStyle: {decal: decal('solid')},
      data: rows.map(function (r) { return r.used; })}];
    if (opts.showOver) {
      series.push({name: I18n.t('alt.over'), type: 'bar', stack: 'cost', color: Theme.colors().series.over,
        itemStyle: {decal: decal(Fmt.PHASE_PATTERNS.oversubscription)}, data: rows.map(function (r) { return r.over; })});
    }
    setHeight('compare', Math.max(f.root * 16, rows.length * f.root * 2.1 + f.root * 6));
    const totals = rows.map(function (r) { return r.used + r.over; });
    const chart = mk('compare', {
      aria: ARIA_DECAL,
      tooltip: {trigger: 'axis', axisPointer: {type: 'shadow'}, valueFormatter: formatter}, legend: legend(f, {top: 0}),
      grid: {left: 10, right: f.root * 1.5, top: f.root * 2.4, bottom: f.root * 2.2, containLabel: true},
      xAxis: axis(f, {type: 'value', name: I18n.t(opts.pct ? 'alt.axisPct' : 'alt.axisUsd'), nameLocation: 'middle', nameGap: f.root * 1.8}),
      yAxis: axis(f, {type: 'category', inverse: true, data: rows.map(function (r) { return r.label; }), splitLine: {show: false},
        axisLabel: Object.assign({color: Theme.colors().muted, fontSize: f.text, width: Math.min(f.w * 0.45, f.root * 22), overflow: 'truncate'},
          Icons.rich(rows.map(function (r) { return r.provider; }), rows.map(function (r) { return r.kind; })))}),
      series: series
    }, I18n.t('alt.title') + '. ' + I18n.t('desc.compare', {n: rows.length, min: formatter(Math.min.apply(null, totals.concat([0]))),
      max: formatter(Math.max.apply(null, totals.concat([0])))}));
    chart.off('click');
    chart.on('click', function (p) { opts.onClick(p.dataIndex); });
    return chart;
  }

  /* entries: [{name, value, color, pattern}]; title names the chart for assistive technologies. */
  function pie(id, entries, title) {
    const f = fonts(id);
    const total = entries.reduce(function (s, e) { return s + e.value; }, 0);
    const parts = entries.map(function (e) { return e.name + ' ' + Fmt.num(total ? 100 * e.value / total : 0, 0) + ' %'; }).join(', ');
    return mk(id, ChartOptions.pie(f, entries), title + '. ' + I18n.t('desc.pie', {parts: parts}));
  }

  function stacked(id, spec) {
    return mk(id, ChartOptions.stacked(fonts(id), spec), spec.description);
  }

  return {setTimeSpan: setTimeSpan, timeFrame: timeFrame, timeAxis: timeAxis, timeZoom: timeZoom, linkZoom: linkZoom, mk: mk, resize: resize, resizeAll: resizeAll, dispose: dispose, setHeight: setHeight,
    axis: axis, legend: legend, fonts: fonts, describe: describe,
    dataTable: dataTable, ARIA_DECAL: ARIA_DECAL, decal: decal, pattern: pattern, cyclePattern: cyclePattern,
    usage: usage, alternatives: alternatives, pie: pie, stacked: stacked};
})();
