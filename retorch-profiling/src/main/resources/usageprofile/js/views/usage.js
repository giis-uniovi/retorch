/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* View: the measured usage of the execution (CPU, memory and disk over time) with its data table. It shares the time axis (range,
   plot margins and zoom) with the execution graph (see Charts.timeFrame). vm: {timeline: {t, cpu, memGb, diskGb}}. */
const UsageView = (function () {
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
    Charts.describe('usage', text);
    Charts.dataTable('usageData', I18n.t('usage.title'), [I18n.t('data.metric'), I18n.t('data.peak'), I18n.t('data.avg')],
      rows.map(function (r) { return [r.name, Fmt.num(r.peak, 2), Fmt.num(r.avg, 2)]; }));
  }

  function usage(timeline) {
    const colors = Theme.colors().series;
    const f = Charts.fonts('usage');
    const c = Theme.colors();
    const frame = Charts.timeFrame(f);
    const xy = function (values) { return values.map(function (v, i) { return [timeline.t[i], v]; }); };
    const line = function (key, nameKey, data, extra) {
      return Object.assign({name: I18n.t(nameKey), type: 'line', showSymbol: false, data: data, color: colors[key], lineStyle: {width: 2}}, extra);
    };
    const chart = Charts.mk('usage', {
      tooltip: {trigger: 'axis', valueFormatter: function (v) { return Fmt.num(v, 2); }}, legend: Charts.legend(f, {top: 0}),
      grid: {left: frame.left, right: frame.right, top: f.root * 3, bottom: f.root * 3.4},
      xAxis: Charts.timeAxis(f, {splitLine: {show: false}}),
      yAxis: [Charts.axis(f, {type: 'value', name: I18n.t('usage.axisLeft'), nameGap: f.root * 0.6, nameTextStyle: {color: c.muted, fontSize: f.text, align: 'left'}}),
        Charts.axis(f, {type: 'value', name: I18n.t('usage.axisRight'), splitLine: {show: false}, nameGap: f.root * 0.6, nameTextStyle: {color: c.muted, fontSize: f.text, align: 'right'}})],
      // The wheel zooms only with Ctrl and touch drags are not captured, so the chart never traps page scrolling.
      dataZoom: Charts.timeZoom(f),
      series: [
        line('cpu', 'usage.cpu', xy(timeline.cpu)), line('mem', 'usage.mem', xy(timeline.memGb), {lineStyle: {width: 2, type: 'dashed'}}),
        line('disk', 'usage.disk', xy(timeline.diskGb), {yAxisIndex: 1, lineStyle: {width: 2, type: 'dotted'}})]
    });
    Charts.linkZoom('usage');
    usageSummary(timeline);
    return chart;
  }

  function render(vm) { usage(vm.timeline); }

  return {render: render};
})();
